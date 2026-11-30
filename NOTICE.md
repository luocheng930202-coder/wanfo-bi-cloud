# 来源与许可证

`wanfo-bi-cloud` 在 RuoYi-Cloud 与 RuoYi-Cloud-Vue 基础上开发，保留原作者的 MIT 许可及版权声明。

- 后端上游：https://gitee.com/y_project/RuoYi-Cloud ，许可证见 [Wanfo-Cloud/LICENSE](Wanfo-Cloud/LICENSE)。
- 前端上游：https://gitee.com/y_project/RuoYi-Cloud-Vue ，许可证见 [Wanfo-Cloud-Vue/LICENSE](Wanfo-Cloud-Vue/LICENSE)。
- 新增 BI 数据源、数据集、图表、看板、大屏、模板、填报与数据权限能力。
- Java 包前缀调整为 `com.wanfo`；内部 `ruoyi-*` 服务标识保留兼容。
- 本次发布从清理后的源码快照建立单仓库历史。旧仓库完整历史在维护者本地备份中保留，未携带其中旧示例密钥进入新仓库。

第三方库分别遵守其原许可证；依赖版本记录在 Maven POM 和前端 package-lock.json 中。

## 行政区地图数据

项目原有的省市行政区边界快照取自 DataV.GeoAtlas。其公开说明限定学习交流用途。地图加载代码和边界数据分别核查。供外部评审的精简源码已剔除这批边界及其长沙派生测试文件；运行完整行政区地图需要另备授权范围覆盖实际用途的数据。见[阿里云区划选择器说明](https://help.aliyun.com/zh/datav/datav-7-0/user-guide/datav-geoatlas-widgets/)。

## 素材来源补充（2026年11月22日）

固定上游提交核查确认101项素材具有 RuoYi-Cloud-Vue3 的 MIT 来源。历史上`Wanfo-Cloud-Vue/src/assets/bi/materials/`中的12项边框/几何素材与 DataEase GPL-3.0上游一致；经用户明确授权，当前活动文件及内嵌素材库已改为独立基础几何绘制的原创MIT素材，保持原路径和编号。旧文件仅保留在本机私有审查备份；旧看板中的历史内嵌内容未被自动改写，也未被重新授予MIT许可。

其余17项品牌、主题和封面图片已由用户确认是其通过AI生成，原图未替换，声明和指纹已记录，不虚构原始生成任务或工具条款。逐文件依据见 [素材核查清单](doc/开源与商业化/素材来源与再分发待确认清单.csv)、[来源说明](doc/开源与商业化/第三方素材许可说明.md) 和 [原创替换验收](doc/开源与商业化/原创素材替换与旧看板兼容验收.md)。公共MIT不替代第三方许可和历史内容的适用许可；内部候选不代表正式分发放行。
