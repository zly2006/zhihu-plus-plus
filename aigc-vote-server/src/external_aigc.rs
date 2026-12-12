/*
 * Zhihu++ - Free & Ad-Free Zhihu client for all platforms.
 * Copyright (C) 2024-2026, zly2006 <i@zly2006.me>
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published by
 * the Free Software Foundation (version 3 only).
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU Affero General Public License for more details.
 *
 * You should have received a copy of the GNU Affero General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

//! 外部投票统计、榜单刷新及查询失败时的本地回退。

use std::sync::atomic::{AtomicBool, AtomicI64, Ordering};
use std::time::Duration;

use serde::{Deserialize, Serialize};
use sqlx::{PgPool, Row};

use super::{BlankStr, ExternalAigcSource, PostgresVoteStore, ServiceError, now_epoch_seconds};

const EXTERNAL_AIGC_SOURCE: &str = "zhihuai";
const EXTERNAL_AIGC_BASE_URL: &str = "https://zhihuai.sx349.xyz";
const EXTERNAL_AIGC_RESPONSE_WAIT_MILLIS: u64 = 500;
const EXTERNAL_AIGC_BACKGROUND_TIMEOUT_MILLIS: u64 = 5_000;
const EXTERNAL_AIGC_LEADERBOARD_REFRESH_INTERVAL_SECONDS: i64 = 300;
static EXTERNAL_AIGC_LEADERBOARD_REFRESH_IN_FLIGHT: AtomicBool = AtomicBool::new(false);
static EXTERNAL_AIGC_LEADERBOARD_LAST_REFRESH_ATTEMPT_AT: AtomicI64 = AtomicI64::new(0);

/// 从 zhihuai.sx349.xyz 解析到的单条内容投票统计。
#[derive(Debug, Clone, Deserialize, Serialize)]
struct ExternalAigcContentStats {
    #[serde(default)]
    content_type: String,
    #[serde(default)]
    content_id: String,
    #[serde(default)]
    total_votes: i64,
    #[serde(default)]
    voter_count: i64,
    #[serde(default)]
    total_downvotes: i64,
    #[serde(default)]
    downvoter_count: i64,
}

/// 从 zhihuai.sx349.xyz 榜单文件解析到的内容列表。
#[derive(Debug, Deserialize)]
struct ExternalAigcLeaderboard {
    #[serde(default)]
    content: Vec<ExternalAigcContentStats>,
}

impl PostgresVoteStore {
    /// 每次查询都启动当前内容外部源刷新；最多等 500ms，超时则读缓存并让后台继续更新。
    pub(super) async fn external_aigc_stats(
        &self,
        content_type: &str,
        content_id: &str,
    ) -> Option<ExternalAigcSource> {
        match self
            .refresh_external_aigc_stats(content_type, content_id)
            .await
        {
            Ok(Some(source)) => Some(source),
            _ => cached_external_aigc_stats(&self.pool, content_type, content_id)
                .await
                .ok()
                .flatten(),
        }
    }

    /// 刷新当前内容的 zhihuai 统计，同时异步缓存 24 小时榜和历史总榜数据。
    async fn refresh_external_aigc_stats(
        &self,
        content_type: &str,
        content_id: &str,
    ) -> Result<Option<ExternalAigcSource>, ServiceError> {
        let client = self
            .external_client
            .get_or_try_init(|| async {
                reqwest::Client::builder()
                    .timeout(Duration::from_millis(
                        EXTERNAL_AIGC_BACKGROUND_TIMEOUT_MILLIS,
                    ))
                    .build()
            })
            .await
            .map_err(|error| ServiceError::internal(error.to_string()))?;
        let refreshed_at = now_epoch_seconds();

        let mut current_refresh = spawn_external_aigc_content_cache_refresh(
            self.pool.clone(),
            client.clone(),
            content_type.to_string(),
            content_id.to_string(),
            refreshed_at,
        );
        spawn_external_aigc_leaderboard_cache_refresh(
            self.pool.clone(),
            client.clone(),
            refreshed_at,
        );

        match tokio::time::timeout(
            Duration::from_millis(EXTERNAL_AIGC_RESPONSE_WAIT_MILLIS),
            &mut current_refresh,
        )
        .await
        {
            Ok(Ok(result)) => result,
            _ => Ok(None),
        }
    }
}

/// 后台刷新当前内容的 zhihuai 统计；调用方可以只短暂等待，超时后任务仍继续写缓存。
fn spawn_external_aigc_content_cache_refresh(
    pool: PgPool,
    client: reqwest::Client,
    content_type: String,
    content_id: String,
    refreshed_at: i64,
) -> tokio::task::JoinHandle<Result<Option<ExternalAigcSource>, ServiceError>> {
    tokio::spawn(async move {
        refresh_external_aigc_content_cache(
            &pool,
            &client,
            &content_type,
            &content_id,
            refreshed_at,
        )
        .await
    })
}

/// 请求 zhihuai 当前内容统计并写入本地缓存；外部源失败时由调用方回退读取旧缓存。
async fn refresh_external_aigc_content_cache(
    pool: &PgPool,
    client: &reqwest::Client,
    content_type: &str,
    content_id: &str,
    refreshed_at: i64,
) -> Result<Option<ExternalAigcSource>, ServiceError> {
    if let Ok(stats) = fetch_external_aigc_content_stats(client, content_type, content_id).await {
        let source = stats.to_source_with_identity(content_type, content_id, refreshed_at);
        upsert_external_aigc_cache(pool, &source, &stats).await?;
        return Ok(Some(source));
    }
    Ok(None)
}

/// 后台刷新 zhihuai 24 小时榜和历史总榜缓存；失败不影响当前内容投票状态返回。
fn spawn_external_aigc_leaderboard_cache_refresh(
    pool: PgPool,
    client: reqwest::Client,
    refreshed_at: i64,
) {
    let last_attempt = EXTERNAL_AIGC_LEADERBOARD_LAST_REFRESH_ATTEMPT_AT.load(Ordering::Relaxed);
    if refreshed_at - last_attempt < EXTERNAL_AIGC_LEADERBOARD_REFRESH_INTERVAL_SECONDS {
        return;
    }
    if EXTERNAL_AIGC_LEADERBOARD_REFRESH_IN_FLIGHT
        .compare_exchange(false, true, Ordering::Acquire, Ordering::Relaxed)
        .is_err()
    {
        return;
    }
    EXTERNAL_AIGC_LEADERBOARD_LAST_REFRESH_ATTEMPT_AT.store(refreshed_at, Ordering::Relaxed);
    tokio::spawn(async move {
        let _ = refresh_external_aigc_leaderboard_cache(&pool, &client, refreshed_at).await;
        EXTERNAL_AIGC_LEADERBOARD_REFRESH_IN_FLIGHT.store(false, Ordering::Release);
    });
}

/// 将 zhihuai 榜单批量写入缓存表；调用方负责决定是否阻塞当前请求。
async fn refresh_external_aigc_leaderboard_cache(
    pool: &PgPool,
    client: &reqwest::Client,
    refreshed_at: i64,
) -> Result<(), ServiceError> {
    for path in ["/data/rolling24h.json", "/data/alltime.json"] {
        if let Ok(leaderboard) = fetch_external_aigc_leaderboard(client, path).await {
            for stats in leaderboard.content {
                if stats.content_type.is_blank() || stats.content_id.is_blank() {
                    continue;
                }
                let source = stats.to_source(refreshed_at);
                upsert_external_aigc_cache(pool, &source, &stats).await?;
            }
        }
    }

    Ok(())
}

/// 调用 zhihuai resolve 接口，获取当前内容的外部投票统计。
async fn fetch_external_aigc_content_stats(
    client: &reqwest::Client,
    content_type: &str,
    content_id: &str,
) -> Result<ExternalAigcContentStats, ServiceError> {
    let response = client
        .get(format!("{EXTERNAL_AIGC_BASE_URL}/api/v1/resolve"))
        .query(&[("content_type", content_type), ("content_id", content_id)])
        .send()
        .await
        .map_err(|error| ServiceError::internal(error.to_string()))?;
    if !response.status().is_success() {
        return Err(ServiceError::internal(format!(
            "external AIGC source returned {}",
            response.status()
        )));
    }
    response
        .json()
        .await
        .map_err(|error| ServiceError::internal(error.to_string()))
}

/// 读取 zhihuai 的榜单 JSON，用于把榜单内容批量写入本地缓存。
async fn fetch_external_aigc_leaderboard(
    client: &reqwest::Client,
    path: &str,
) -> Result<ExternalAigcLeaderboard, ServiceError> {
    let response = client
        .get(format!("{EXTERNAL_AIGC_BASE_URL}{path}"))
        .send()
        .await
        .map_err(|error| ServiceError::internal(error.to_string()))?;
    if !response.status().is_success() {
        return Err(ServiceError::internal(format!(
            "external AIGC leaderboard returned {}",
            response.status()
        )));
    }
    response
        .json()
        .await
        .map_err(|error| ServiceError::internal(error.to_string()))
}

/// 将 zhihuai 当前内容或榜单统计写入本地缓存表。
async fn upsert_external_aigc_cache(
    pool: &PgPool,
    source: &ExternalAigcSource,
    raw: &ExternalAigcContentStats,
) -> Result<(), ServiceError> {
    sqlx::query(
        r#"
        INSERT INTO external_aigc_content_cache (
            source,
            content_type,
            content_id,
            total_votes,
            voter_count,
            total_downvotes,
            downvoter_count,
            refreshed_at,
            raw_json
        ) VALUES ($1, $2, $3, $4, $5, $6, $7, $8, $9::jsonb)
        ON CONFLICT(source, content_type, content_id) DO UPDATE SET
            total_votes = EXCLUDED.total_votes,
            voter_count = EXCLUDED.voter_count,
            total_downvotes = EXCLUDED.total_downvotes,
            downvoter_count = EXCLUDED.downvoter_count,
            refreshed_at = EXCLUDED.refreshed_at,
            raw_json = EXCLUDED.raw_json
        "#,
    )
    .bind(&source.source)
    .bind(&source.content_type)
    .bind(&source.content_id)
    .bind(source.total_votes)
    .bind(source.voter_count)
    .bind(source.total_downvotes)
    .bind(source.downvoter_count)
    .bind(source.refreshed_at)
    .bind(serde_json::to_string(raw).map_err(|error| ServiceError::internal(error.to_string()))?)
    .execute(pool)
    .await?;
    Ok(())
}

/// 外部源刷新失败时，从本地缓存读取最近一次 zhihuai 统计。
async fn cached_external_aigc_stats(
    pool: &PgPool,
    content_type: &str,
    content_id: &str,
) -> Result<Option<ExternalAigcSource>, ServiceError> {
    let row = sqlx::query(
        r#"
        SELECT
            source,
            content_type,
            content_id,
            total_votes,
            voter_count,
            total_downvotes,
            downvoter_count,
            refreshed_at
        FROM external_aigc_content_cache
        WHERE source = $1 AND content_type = $2 AND content_id = $3
        "#,
    )
    .bind(EXTERNAL_AIGC_SOURCE)
    .bind(content_type)
    .bind(content_id)
    .fetch_optional(pool)
    .await?;

    row.map(|row| {
        Ok(ExternalAigcSource {
            source: row.try_get("source")?,
            content_type: row.try_get("content_type")?,
            content_id: row.try_get("content_id")?,
            total_votes: row.try_get("total_votes")?,
            voter_count: row.try_get("voter_count")?,
            total_downvotes: row.try_get("total_downvotes")?,
            downvoter_count: row.try_get("downvoter_count")?,
            refreshed_at: row.try_get("refreshed_at")?,
        })
    })
    .transpose()
}

impl ExternalAigcContentStats {
    /// 将榜单中的 zhihuai 统计转换成服务端响应使用的外部源结构。
    fn to_source(&self, refreshed_at: i64) -> ExternalAigcSource {
        self.to_source_with_identity(&self.content_type, &self.content_id, refreshed_at)
    }

    /// 将 zhihuai 统计转换成服务端响应结构；resolve 接口会从路径参数补齐内容标识。
    fn to_source_with_identity(
        &self,
        content_type: &str,
        content_id: &str,
        refreshed_at: i64,
    ) -> ExternalAigcSource {
        ExternalAigcSource {
            source: EXTERNAL_AIGC_SOURCE.to_string(),
            content_type: content_type.to_string(),
            content_id: content_id.to_string(),
            total_votes: self.total_votes,
            voter_count: self.voter_count,
            total_downvotes: self.total_downvotes,
            downvoter_count: self.downvoter_count,
            refreshed_at,
        }
    }
}
