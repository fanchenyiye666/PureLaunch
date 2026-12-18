# 预览包与发布准备

## 签名选择

- 默认 `bash gradlew :app:assembleRelease` 在未配置发布密钥时生成未签名 APK，不能直接安装。CI 上传这个包以便后续独立签署。不要把 GitHub Actions 的未签名产物当作安装包分发。
- 本地预览使用 `bash gradlew -PpreviewSigning=true :app:assembleRelease`，启用 R8 和调试密钥签名，可覆盖同一开发机生成的旧预览版本。Windows 改用 gradlew.bat。不同签名通常无法覆盖安装。
- 正式发布前请独立保管发布密钥。由受信任的构建环境设置 PURE_KEYSTORE（绝对路径）、PURE_STORE_PASSWORD、PURE_ALIAS、PURE_KEY_PASSWORD。不要开启 previewSigning。执行 `bash gradlew :app:assembleRelease`，再用 Android Build Tools 的 apksigner verify --verbose --print-certs 验证。对外公布 SHA-256 和签名证书摘要。切换正式签名前先说明升级和迁移方式。
- 主 APK 输出目录通过 `bash gradlew -q :app:printBuildDirectory` 查询。R8 mapping 文件留存于私有构建档案。

本次本地预览 APK 的签名证书 SHA-256 为 `dede7827d0cd73cd4641e0a608d1674fecd816d81eb3694c23a9a24eed2df3d4`。此摘要只用于核对这次构建。

## 上线前清单

1. 在干净环境重新构建，检查 CI 和 [测试记录](TESTING.md)。无障碍功能应在受控测试设备上单独授权验证。完成真实多层广告、厂商后台管理、网络切换和误点测试。
2. 确认自己的许可选择、第三方许可及应用商店或分发渠道要求。公开仓库没有为原创代码指定额外开源许可。
3. 公开源文件时检查 git status、密钥扫描和截图。仅选择源代码、构建脚本、匿名示例和文档。不要上传 local.properties、.test、Gradle 缓存、私钥、用户截图或来自第三方的安装包。
4. 当前以 GitHub 预发布形式提供测试包。发布说明中注明与其他 VPN 的互斥、权限范围、误点风险和回退步骤。不要以单次练习场结果宣传实际广告拦截率。

## 工程说明

工作流位于 .github/workflows/android.yml，执行单元测试、Lint 及两个模块的构建，不接触发布密钥。仓库中 gradlew 通过 bash 调用，兼容 Windows 导出的文件权限。Gradle 分发包固定 SHA-256，Shizuku SDK 固定 13.1.5。高级防护可通过 [Shizuku UserService](https://github.com/RikkaApps/Shizuku-API) 执行，接口只接收电池豁免开关、普通应用 UID 与流量策略动作，另提供服务销毁操作。针对流量策略，应验证未限制、限制、解除三步，并确认没有改变其他应用或全局设置。
