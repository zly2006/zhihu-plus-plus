# rs-zse-sign（历史实现，仅留档）

这个 crate 是 zse96 v2 签名的 Rust 实现，现已不再使用，保留只为对照算法。它不参与任何构建：没有 Gradle、Cargo 工作区、JNI 或 CI 引用它，不会被编译，也不会进入任何安装包。

现行实现是纯 Kotlin 的 [`ZseSigner.kt`](../shared-core/src/commonMain/kotlin/com/github/zly2006/zhihu/util/ZseSigner.kt)，由 `shared-domain` 的 `ZhihuFetchSignature.kt` 调用，覆盖全部平台。

- `src/lib.rs`：加密算法和 `zse_signer` 动态库。导出的 `Java_com_github_zly2006_zhihu_util_ZseRustSigner_encrypt` 对应的 Kotlin 类已不存在。
- `src/decrypt.rs`：zse96 解密。
- `src/main.rs`：`zse_test` 命令行，输入能解密就输出明文，否则输出签名。

本机对照算法时可直接运行：

```bash
cargo run --manifest-path rs-zse-sign/Cargo.toml -- <输入>
```
