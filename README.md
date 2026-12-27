# 倾读

一款原生 Android 阅读应用，使用 Kotlin、Jetpack Compose、Room 与 DataStore 构建。支持本地书籍与番茄、七猫小说在线阅读，无账号、广告或云同步。

## 功能

- 番茄与七猫小说搜索、书籍入架、目录加载与单章正文在线阅读
- 导入 TXT（UTF-8 / GBK）与 EPUB，管理、搜索、筛选、置顶、重命名和移除书籍
- 精确分页、阅读进度和阅读时长本地记录
- 仿真、覆盖、滑动、滚动四种翻页方式
- 字号、字体、行距、页边距、页面底色、亮度和屏幕常亮设置
- 深色模式、书签、段落划线与文字批注
- 手机、折叠屏和平板响应式布局，边到边绘制和原生页面过渡

## 构建

需要 JDK 17+ 与 Android SDK 35。在 `local.properties` 中设置本机 `sdk.dir`（该文件不入库），然后执行：

```powershell
.\gradlew.bat assembleDebug
```

调试 APK 输出到 `app/build/outputs/apk/debug/app-debug.apk`。

### 一键构建正式版

双击根目录的 `build-release.bat`，脚本会自动完成 JDK 17 检测、签名证书准备、Release 构建、APK 验签和 SHA-256 校验：

```text
dist/qingdu-v<version>-release.apk
```

首次运行会生成 `keystore/qingdu-release.jks` 和 `keystore.properties`，两者已加入 `.gitignore`。升级同一应用时必须保留并复用这份证书，请离线妥善备份，切勿提交到仓库。

### 在线书源后端

番茄与七猫书源开箱即用；微信读书与 QQ 阅读需要自行部署配套后端，并在 `app/src/main/java/com/qingdu/reader/core/source/weread/WereadBackendConfig.kt` 中填写服务地址与 API Key。留空时相关书源会提示“后端尚未配置”，其余功能不受影响。微信读书 v3 请求签名的具体实现未包含在本开源版本中，接入时需自行实现。请勿将私有后端地址或密钥提交到仓库。

## 数据说明

导入的文件复制到应用私有目录；书籍、进度、书签与批注存入 Room，阅读偏好存入 DataStore。番茄与七猫书籍仅保存书籍标识和本地阅读进度，目录与正文按需联网获取，全本下载后可离线阅读。移除本地书籍会同时删除其文件及关联阅读数据，操作前会明确提示。

## 许可证

本项目基于 [GPL-3.0](LICENSE) 许可证开源发布，仅供学习交流使用。
