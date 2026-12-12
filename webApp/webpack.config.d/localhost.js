// Chunk/Wasm URLs follow the selected version's script, never the page/bridge base URL.
config.output.publicPath = 'auto';
if (config.mode === 'production') {
    // Skiko 按脚本目录定位资源，避免 Webpack 把构建机的 file:// 地址写进发布包。
    const {DefinePlugin, RuntimeGlobals} = require('webpack');
    config.plugins.push(new DefinePlugin({'import.meta.url': RuntimeGlobals.publicPath}));
}
// Kotlin 的 DevServer DSL 尚未暴露 host；仅允许本机访问开发服务器。
if (config.devServer) {
    config.devServer.host = '127.0.0.1';
    config.devServer.allowedHosts = ['127.0.0.1'];
    config.devServer.headers = {'Cache-Control': 'no-store'};
}
