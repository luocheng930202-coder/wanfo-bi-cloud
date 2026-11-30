<template>
  <div class="component-inspector">
    <el-tabs v-model="subTab" stretch class="sub-tabs">
      <el-tab-pane label="布局" name="layout">
        <el-form label-position="top" :disabled="disabled" class="property-form">
          <template v-if="screen">
            <div class="property-section">容器归属</div>
            <el-select v-model="targetContainer" aria-label="目标容器"><el-option v-for="c in containers" :key="c.key" :value="c.key" :label="c.title || '未命名容器'"/></el-select>
            <div class="property-actions"><el-button :disabled="disabled || !targetContainer" @click="emit('attach')">放入容器</el-button><el-button :disabled="disabled || !panel.parentKey" @click="emit('detach')">移出容器</el-button></div>
          </template>
          <el-form-item label="组件名称"><el-input :model-value="panel.title" maxlength="200" @update:model-value="v => patch({ title: v })"/></el-form-item>
          <div class="property-section">{{ screen ? '位置与尺寸（像素）' : '位置与尺寸' }}</div>
          <div class="geometry-grid">
            <el-form-item v-for="(label, key) in geometryLabels" :key="key" :label="label">
              <el-input type="number" :model-value="geometryDraft[key]" @update:model-value="v=>geometryDraft[key]=v" @blur="commitGeometry(key,geometryDraft[key])" @keyup.enter="commitGeometry(key,geometryDraft[key])"/>
            </el-form-item>
          </div>
          <div v-if="screen" class="property-actions">
            <el-button :disabled="disabled" @click="emit('layer', -1)">下移一层</el-button>
            <el-button :disabled="disabled" @click="emit('layer', 1)">上移一层</el-button>
          </div>
          <el-divider/>
          <div class="property-actions">
            <el-button :disabled="disabled || duplicateDisabled" @click="emit('duplicate')">复制组件</el-button>
            <el-button type="danger" plain :disabled="disabled" @click="emit('remove')">删除组件</el-button>
          </div>
        </el-form>
      </el-tab-pane>
      <el-tab-pane label="样式" name="style">
        <el-form label-position="top" :disabled="disabled" class="property-form">
          <h3 class="inspector-section-title">基础设置</h3>
          <el-form-item v-if="['text','clock','kpi'].includes(panel.componentType || '')" label="内容字号"><el-input-number :model-value="panel.style?.fontSize || 18" :min="10" :max="96" :precision="0" @update:model-value="v => patchStyle({fontSize:v})"/></el-form-item>
          <el-form-item label="文字颜色"><div class="text-color-editor"><el-color-picker :model-value="panel.style?.textColor || appearance.textColor" color-format="hex" aria-label="组件文字颜色" @update:model-value="v => applyTextColor(v)"/><el-input :model-value="colorDraft" @update:model-value="v=>colorDraft=v" maxlength="7" aria-label="组件文字颜色HEX" placeholder="#RRGGBB" @blur="applyTextColor(colorDraft)" @keyup.enter="applyTextColor(colorDraft)"/><el-button link @click="patchStyle({textColor:null})">跟随主题</el-button></div><small v-if="colorError" class="color-error" role="alert">{{colorError}}</small><div class="text-color-swatches"><button v-for="color in textColors" :key="color" type="button" :style="{background:color}" :aria-label="'文字颜色 '+color" :title="color" @click="applyTextColor(color)"/></div><small class="property-help">同时作用于组件标题与正文；指标阈值命中时保留阈值颜色。</small></el-form-item>
          <el-form-item label="透明背景"><el-switch :model-value="!!panel.style?.transparent" @update:model-value="v => patchStyle({transparent:v})"/></el-form-item>
          <el-form-item label="组件名称"><el-input :model-value="panel.title" maxlength="200" aria-label="样式组件名称" @update:model-value="v => patch({ title: v })" /></el-form-item>
          <el-form-item v-if="panel.componentType !== 'border' && panel.componentType !== 'line'" label="显示标题" class="inline-switch"><el-switch :model-value="panel.style!.showTitle" @update:model-value="v => patchStyle({ showTitle: v })"/></el-form-item>
          <el-form-item v-if="panel.componentType !== 'border' && panel.componentType !== 'line'" label="标题对齐">
            <el-radio-group :model-value="panel.style!.titleAlign" class="title-align-control" aria-label="标题对齐" @update:model-value="v => patchStyle({ titleAlign: v })"><el-radio-button value="left">左对齐</el-radio-button><el-radio-button value="center">居中</el-radio-button><el-radio-button value="right">右对齐</el-radio-button></el-radio-group>
          </el-form-item>
          <el-form-item v-if="panel.componentType === 'text'" label="文本内容"><el-input :model-value="panel.content!.text" type="textarea" :rows="7" maxlength="2000" show-word-limit @update:model-value="v => patchContent({ text: v })"/></el-form-item>
          <el-form-item v-if="panel.componentType === 'clock'" label="时钟格式"><el-select :model-value="panel.content?.text || 'HH:mm:ss'" aria-label="时钟格式" @update:model-value="v => patchContent({ text: v })"><el-option v-for="f in clockFormats" :key="f" :label="f" :value="f"/></el-select></el-form-item>
          <p v-if="panel.componentType === 'clock'" class="property-help">时钟在预览与发布查看端本地走时，不查询业务数据。</p>
          <template v-if="panel.componentType === 'scene3d'">
            <div class="property-section">3D 场景</div>
            <el-alert v-if="panel.content?.scene3d?.enabled===false" type="warning" :closable="false" :title="panel.content.scene3d.fallbackReason || '场景配置不受支持，当前显示静态预览'" show-icon><template #default><el-button link type="primary" @click="restoreSceneDefaults">恢复默认场景</el-button></template></el-alert>
            <el-form-item label="场景类型"><el-select :model-value="panel.content?.scene3d?.mode || 'building'" aria-label="3D 场景类型" @update:model-value="v => patchSceneMode(v)"><el-option label="真实GLB模型" value="model"/><el-option label="食堂建筑" value="building"/><el-option label="行政区地图（3D）" value="map"/><el-option label="数据柱图" value="chart"/></el-select></el-form-item>
            <el-form-item label="镜头预设"><el-select :model-value="panel.content?.scene3d?.cameraPreset || 'orbit'" aria-label="3D镜头预设" @update:model-value="v=>patchContent({scene3d:{...panel.content?.scene3d,schemaVersion:1,cameraPreset:v}})"><el-option label="环绕视角" value="orbit"/><el-option label="俯视" value="top"/><el-option label="正视" value="front"/></el-select></el-form-item><template v-if="panel.content?.scene3d?.mode==='map'">
              <p class="property-help">行政区着色绑定编码模式的地图图表。学校点位绑定带标准point_*结果别名的表格图表：学校编码、名称、区县编码、经度、纬度；同次查询须限定一个区县。点位使用授权结果，可在预览中选择学校查看详情，也可用列表选择。</p>
              <el-button plain :disabled="disabled" @click="subTab='data'">设置地图数据</el-button>
            </template>
            <p v-else-if="panel.content?.scene3d?.mode==='chart'" class="property-help">在“数据”页绑定已有图表，使用第一个维度和度量绘制柱图；未绑定时不生成示例业务值。</p>
            <p v-else-if="panel.content?.scene3d?.mode!=='model'" class="property-help">当前为程序化食堂建筑示意，非实际学校模型。场景可在画布中拖动、缩放并随版本保存。</p>
          </template>
          <template v-if="panel.content?.decoration">
            <div class="property-section">装饰样式</div>
            <el-form-item label="颜色"><el-color-picker :model-value="panel.content.decoration.color" color-format="hex" @update:model-value="v => patchDecoration({ color: v })"/></el-form-item>
            <el-form-item label="线宽"><el-input-number :model-value="panel.content.decoration.stroke" :min="1" :max="12" @update:model-value="v => patchDecoration({ stroke: v })"/></el-form-item>
            <el-form-item label="线型"><el-select :model-value="panel.content.decoration.pattern" @update:model-value="v => patchDecoration({ pattern: v })"><el-option label="实线" value="solid"/><el-option label="虚线" value="dashed"/><el-option label="点线" value="dotted"/></el-select></el-form-item>
            <el-form-item v-if="panel.componentType === 'border'" label="圆角"><el-input-number :model-value="panel.content.decoration.radius" :min="0" :max="80" @update:model-value="v => patchDecoration({ radius: v })"/></el-form-item>
            <el-form-item v-else-if="panel.componentType === 'line'" label="方向"><el-select :model-value="panel.content.decoration.direction" @update:model-value="v => patchDecoration({ direction: v })"><el-option label="水平" value="horizontal"/><el-option label="垂直" value="vertical"/></el-select></el-form-item>
          </template>
          <template v-if="panel.componentType==='video' || (panel.componentType==='scene3d' && panel.content?.scene3d?.mode==='model')">
            <div class="property-section">{{panel.componentType==='video'?'视频素材':'GLB模型素材'}}</div><p v-if="assetError" role="alert">{{assetError}}</p><label class="asset-upload">{{assetUploading?'正在上传与校验…':'上传本地素材'}}<input type="file" :accept="panel.componentType==='video'?'.mp4,.webm':'.glb'" :disabled="disabled||assetUploading" @change="uploadAsset"/></label><p class="property-help">{{panel.componentType==='video'?'MP4/WebM最多20MB，默认静音；支持平铺为背景，低层放置后再叠加其他组件。':'自包含GLB2最多10MB，纹理最多1024像素；不允许外部资源、压缩几何或数据URI。播放模型首段内置动画。'}}</p><el-button :disabled="disabled||assetUploading" @click="loadAssets">选择已上传素材</el-button><el-select v-if="assetOptions.length" :model-value="panel.componentType==='video'?panel.content?.media?.assetId:panel.content?.model?.assetId" aria-label="已上传媒体素材" @update:model-value="setAsset"><el-option v-for="asset in assetOptions" :key="asset.id" :label="asset.name" :value="asset.id"/></el-select>
            <template v-if="panel.componentType==='video'"><el-form-item label="画面适配"><el-select :model-value="panel.content?.media?.fit || 'contain'" @update:model-value="v=>patchMedia({fit:v})"><el-option value="contain" label="完整显示"/><el-option value="cover" label="填满裁剪"/></el-select></el-form-item><el-form-item label="预览自动播放（静音）"><el-switch :model-value="!!panel.content?.media?.autoplay" @update:model-value="v=>patchMedia({autoplay:!!v})"/></el-form-item><el-form-item label="循环播放"><el-switch :model-value="panel.content?.media?.loop!==false" @update:model-value="v=>patchMedia({loop:!!v})"/></el-form-item></template>
            <template v-else><el-form-item label="节点匹配字段"><el-input :model-value="panel.content?.model?.nodeField" placeholder="查询维度别名；留空用首个维度" @update:model-value="v=>patchModel({nodeField:v})"/></el-form-item><el-form-item label="数值字段"><el-input :model-value="panel.content?.model?.valueField" placeholder="查询度量别名；留空用首个度量" @update:model-value="v=>patchModel({valueField:v})"/></el-form-item><el-form-item label="大于此值告警"><el-input-number :model-value="panel.content?.model?.alertAbove" :min="-1000000000000" :max="1000000000000" @update:model-value="v=>patchModel({alertAbove:v ?? null})"/></el-form-item><el-form-item label="正常颜色"><el-color-picker :model-value="panel.content?.model?.normalColor || '#38BDF8'" color-format="hex" @update:model-value="v=>v&&patchModel({normalColor:v})"/></el-form-item><el-form-item label="告警颜色"><el-color-picker :model-value="panel.content?.model?.alertColor || '#F87171'" color-format="hex" @update:model-value="v=>v&&patchModel({alertColor:v})"/></el-form-item><el-form-item label="自动环绕"><el-switch :model-value="!!panel.content?.model?.autoRotate" @update:model-value="v=>patchModel({autoRotate:!!v})"/></el-form-item><el-form-item label="播放首段动画"><el-switch :model-value="!!panel.content?.model?.playAnimation" @update:model-value="v=>patchModel({playAnimation:!!v})"/></el-form-item><p class="property-help">在“数据”页绑定图表，按节点名称与字段值精确匹配；重复/未匹配节点不推断、不汇总。双击已匹配节点可触发已有联动。</p></template>
          </template>
          <template v-if="panel.componentType === 'image'">
            <div class="property-section">图片内容</div>
            <slot name="image"/>
          </template>
          <div class="property-section">展示动效</div>
          <el-form-item label="启用动效"><el-switch :model-value="!!panel.style?.motion?.enabled" aria-label="启用组件动效" @update:model-value="v=>patchMotion({enabled:!!v})"/></el-form-item>
          <template v-if="panel.style?.motion?.enabled"><el-form-item label="动效"><el-select :model-value="panel.style.motion.preset" aria-label="组件动效类型" @update:model-value="v=>patchMotion({preset:v})"><el-option label="无" value="none"/><el-option label="淡入" value="fade"/><el-option label="上移入场" value="rise"/><el-option label="呼吸高亮" value="pulse"/><el-option label="扫描光线" value="scan"/></el-select></el-form-item><el-form-item label="持续时间（毫秒）"><el-input-number :model-value="panel.style.motion.durationMs" :min="200" :max="5000" :step="100" @update:model-value="v=>patchMotion({durationMs:v})"/></el-form-item><el-form-item label="延迟（毫秒）"><el-input-number :model-value="panel.style.motion.delayMs" :min="0" :max="5000" :step="100" @update:model-value="v=>patchMotion({delayMs:v})"/></el-form-item><el-form-item v-if="panel.componentType==='kpi'" label="数字滚动"><el-switch :model-value="panel.style.motion.numberRoll" @update:model-value="v=>patchMotion({numberRoll:!!v})"/></el-form-item></template><p class="property-help">动效仅在交互预览和发布查看中播放；尊重系统减少动态效果设置。后台页面暂停数字滚动。</p>
          <DashboardNumberFormatEditor v-if="panel.chartId" :model-value="panel.style!.numberFormat" :appearance="appearance" @update:model-value="v => patchStyle({ numberFormat: v })"/>
          <DashboardMetricStyleEditor v-if="panel.chartId" :model-value="panel.style!.metrics" :metrics="metricKeys" :appearance="appearance" @update:model-value="v => patchStyle({ metrics: v })"/>
        </el-form>
      </el-tab-pane>
      <el-tab-pane label="数据" name="data">
        <div class="property-form">
          <template v-if="panel.chartId">
            <div class="property-section">数据绑定</div>
            <p class="source-name">{{ chartName }}</p>
            <p v-if="panel.componentType === 'kpi'" class="property-help">取当前组件第一个聚合度量，按当前权限与筛选汇总。</p>
            <p v-if="panel.componentType === 'scene3d'" class="property-help">{{ panel.content?.scene3d?.mode==='map'?'行政区地图需绑定编码模式的地图图表，地图范围和下钻字段在源图表中配置；预览及发布时按当前权限查询。':'3D 柱图使用绑定图表的第一个维度和第一个度量；发布后按看板权限查询。' }}</p>
            <el-button :disabled="disabled" @click="emit('replace-chart')">更换图表</el-button>
            <DashboardChartEditor :kind="kind" :layout="layout" :scene="scene" :panel="panel" :id="dashboardId" :version="version" :disabled="disabled" @apply="(_key, config, payload) => emit('chart-config', config, payload)"/>
          </template>
          <template v-else-if="panel.componentType==='scene3d' || panel.componentType==='chart' || panel.componentType==='kpi'">
            <div class="property-section">数据绑定</div>
            <p class="property-help">{{ panel.componentType==='scene3d'?(panel.content?.scene3d?.mode==='map'?'选择一个已保存的行政区地图图表，地区值须使用行政区编码；没有合适图表时请先到图表管理中创建。':'绑定已有图表后，在预览和发布中使用该图表的授权查询结果。'):(panel.componentType==='kpi'?'模板布局中的指标卡尚未绑定图表，请选择一个已保存图表后再预览或发布。':'模板布局中的图表尚未绑定，请选择已保存图表；也可先换类型后再配置字段。') }}</p>
            <el-button type="primary" plain :disabled="disabled" @click="emit('replace-chart')">{{ panel.componentType==='scene3d'?(panel.content?.scene3d?.mode==='map'?'绑定行政区地图图表':'绑定图表数据'):(panel.componentType==='kpi'?'绑定指标图表':'绑定图表') }}</el-button>
          </template>
          <p v-else class="property-help">文本、图片、时钟与装饰组件不取数；图表与指标卡请从左侧组件库添加并绑定已保存图表。</p>
        </div>
      </el-tab-pane>
      <el-tab-pane label="交互" name="interaction">
        <div class="property-form">
          <template v-if="panel.componentType==='scene3d' && panel.content?.scene3d?.mode==='map'">
            <el-form-item label="地区跳转"><el-input v-model="regionNavigationText" type="textarea" :rows="5" aria-label="地区跳转映射" placeholder="每行：六位地区编码=看板编号" :disabled="disabled"/></el-form-item>
            <el-button :disabled="disabled" @click="applyRegionNavigation">应用地区跳转</el-button>
            <el-form-item label="上级大屏编号"><el-input-number :model-value="panel.content?.navigation?.home || undefined" :min="1" :precision="0" :disabled="disabled" aria-label="上级大屏编号" @update:model-value="v=>patchContent({navigation:{...panel.content?.navigation,home:v || null}})"/></el-form-item>
            <p class="property-help">仅跳转平台内大屏。预览打开目标草稿，发布查看打开目标发布版；目标重新校验权限。匿名分享不启用跨屏跳转。</p><p v-if="regionNavigationError" role="alert">{{regionNavigationError}}</p>
          </template>
          <p class="property-help">筛选控件与图表联动在整板维度配置，发布后查看端统一生效。</p>
          <el-button :disabled="disabled" type="primary" plain @click="emit('open-interaction')">打开筛选与联动</el-button>
        </div>
      </el-tab-pane>
    </el-tabs>
  </div>
</template>
<script setup lang="ts">
import {uploadDashboardMedia,listDashboardMedia} from '@/api/bi/dashboard'
import {onBeforeUnmount} from 'vue'
import { computed, ref, watch, reactive, nextTick } from 'vue'
import { CLOCK_FORMATS, type DashboardAppearance, type Panel, type PanelChartConfig, type PanelResult, type ScreenScene } from '@/api/bi/dashboard'
import {parseRegionTargets} from '@/utils/biDashboardNavigation'
const regionNavigationText=ref(''),regionNavigationError=ref('')
function applyRegionNavigation(){try{const regions=parseRegionTargets(regionNavigationText.value);patchContent({navigation:{...props.panel.content?.navigation,regions}});regionNavigationError.value=''}catch(e){regionNavigationError.value=e instanceof Error?e.message:'跳转配置无效'}}
const clockFormats = CLOCK_FORMATS
import DashboardChartEditor from './DashboardChartEditor.vue'
import DashboardNumberFormatEditor from './DashboardNumberFormatEditor.vue'
import DashboardMetricStyleEditor from './DashboardMetricStyleEditor.vue'

const props = defineProps<{
  panel: Panel
  appearance: DashboardAppearance
  screen: boolean
  disabled?: boolean
  duplicateDisabled?: boolean
  chartName: string
  kind?: 'dashboard' | 'screen'
  layout?: 'grid' | 'absolute'
  scene?: ScreenScene
  dashboardId?: number
  version?: number
  containers: Panel[]
  targetContainer: string
  metricKeys: string[]
}>()
watch(()=>props.panel,()=>{regionNavigationText.value=Object.entries(props.panel.content?.navigation?.regions || {}).map(([code,id])=>`${code}=${id}`).join('\n');regionNavigationError.value=''},{immediate:true})
const emit = defineEmits<{
  (e: 'patch', patch: Partial<Panel>): void
  (e: 'geometry', key: 'x' | 'y' | 'w' | 'h', value: number): void
  (e: 'layer', step: number): void
  (e: 'duplicate'): void
  (e: 'remove'): void
  (e: 'replace-chart'): void
  (e: 'chart-config', config: PanelChartConfig | undefined, payload: PanelResult): void
  (e: 'open-interaction'): void
  (e: 'attach'): void
  (e: 'detach'): void
  (e: 'update:targetContainer', value: string): void
}>()
const subTab = ref('style')
const unboundData = computed(() => {
  const t = String(props.panel.componentType || 'chart')
  if ((t === 'chart' || t === 'kpi') && !props.panel.chartId) return true
  if (t === 'scene3d' && !props.panel.chartId) {
    const mode = props.panel.content?.scene3d?.mode
    return mode === 'map' || mode === 'chart'
  }
  return false
})
const targetContainer = computed({
  get: () => props.targetContainer,
  set: (v: string) => emit('update:targetContainer', v)
})
const geometryLabels = computed(() =>
  props.screen
    ? { x: '横向位置', y: '纵向位置', w: '宽度（像素）', h: '高度（像素）' }
    : { x: '横向位置', y: '纵向位置', w: '宽度（列）', h: '高度（行）' }
)
watch([() => props.panel.key, () => unboundData.value], () => { subTab.value = unboundData.value ? 'data' : 'style' }, { immediate: true })
function patch(p: Partial<Panel>) { emit('patch', p) }
const textColors=['#FFFFFF','#DDF5FF','#111827','#38BDF8','#34D399','#FBBF24','#F87171','#A78BFA']
const geometryDraft=reactive({x:'',y:'',w:'',h:''}),colorDraft=ref(''),colorError=ref('')
function syncGeometry(){for(const key of ['x','y','w','h'] as const)geometryDraft[key]=String(props.panel[key])}
watch(()=>[props.panel.key,props.panel.x,props.panel.y,props.panel.w,props.panel.h],syncGeometry,{immediate:true})
async function commitGeometry(key:'x'|'y'|'w'|'h',value:string){if(value.trim()&&Number.isInteger(Number(value)))emit('geometry',key,Number(value));await nextTick();syncGeometry()}
watch(()=>[props.panel.key,props.panel.style?.textColor,props.appearance.textColor],()=>{colorDraft.value=props.panel.style?.textColor || props.appearance.textColor;colorError.value=''},{immediate:true})
function applyTextColor(value:unknown){if(value==null){patchStyle({textColor:null});return}const color=String(value).trim();if(/^#[0-9a-fA-F]{6}$/.test(color)){colorError.value='';colorDraft.value=color.toUpperCase();patchStyle({textColor:color.toUpperCase()})}else{colorError.value='请输入六位HEX颜色，例如 #38BDF8';colorDraft.value=props.panel.style?.textColor || props.appearance.textColor}}

function patchMotion(value:Record<string,unknown>){patchStyle({motion:{preset:'fade',durationMs:900,delayMs:0,enabled:false,numberRoll:false,...props.panel.style?.motion,...value}})}
const assetUploading=ref(false),assetError=ref(''),assetOptions=ref<{id:string;name:string}[]>([])
let assetAlive=true
onBeforeUnmount(()=>{assetAlive=false})
function patchMedia(value:Record<string,unknown>){patchContent({media:{fit:'contain',autoplay:false,loop:true,...props.panel.content?.media,...value}})}
function patchModel(value:Record<string,unknown>){patchContent({model:{nodeField:'',valueField:'',normalColor:'#38BDF8',alertColor:'#F87171',autoRotate:false,playAnimation:false,...props.panel.content?.model,...value}})}
function setAsset(id:unknown){if(props.panel.componentType==='video')patchMedia({assetId:String(id)});else patchModel({assetId:String(id)})}
async function loadAssets(){assetError.value='';try{const response=await listDashboardMedia(props.panel.componentType==='video'?'video':'model');if(assetAlive)assetOptions.value=response.data || []}catch{assetError.value='素材列表未加载，请核对权限'}}
async function uploadAsset(event:Event){const input=event.target as HTMLInputElement,file=input.files?.[0];input.value='';if(!file||props.disabled||assetUploading.value)return;const panelKey=props.panel.key,kind=props.panel.componentType==='video'?'video':'model';if(file.size>(kind==='video'?20:10)*1024*1024){assetError.value='文件超过大小限制';return}assetUploading.value=true;assetError.value='';try{const response=await uploadDashboardMedia(kind,file);if(assetAlive&&props.panel.key===panelKey)setAsset(response.data.id)}catch{if(assetAlive)assetError.value='上传失败，请核对类型、模型复杂度、个人配额及当前权限'}finally{if(assetAlive)assetUploading.value=false}}
function patchStyle(p: Record<string, unknown>) { patch({ style: { ...props.panel.style!, ...p } }) }
function patchContent(p: Record<string, unknown>) { patch({ content: { ...props.panel.content, ...p } }) }
function patchDecoration(p: Record<string, unknown>) {
  patch({ content: { decoration: { ...props.panel.content!.decoration!, ...p } } })
}
function patchSceneMode(mode: 'map'|'building'|'chart'|'model') {
  patch({ content: { ...props.panel.content, navigation:mode==='map'?props.panel.content?.navigation:undefined, model:mode==='model'?props.panel.content?.model:undefined, scene3d: { ...props.panel.content?.scene3d, schemaVersion:1, mode, enabled:true, fallbackReason:null } } })
}
function restoreSceneDefaults() {
  patch({ content: { ...props.panel.content, navigation:undefined, model:undefined, scene3d: { schemaVersion:1,mode:'building',cameraPreset:'orbit',fallbackMode:'poster',rotateEnabled:true,zoomEnabled:true,enabled:true } } })
}
</script>
<style scoped>
.color-error{color:#C2410C;width:100%;font-size:12px}

.sub-tabs :deep(.el-tabs__header){padding:0 18px;margin-bottom:10px}
.sub-tabs :deep(.el-tabs__item){font-size:14px;height:44px}
.property-form{padding:10px 20px 24px}
.property-section{font-size:14px;font-weight:650;color:#526078;margin:16px 0 10px}
.property-help{font-size:12px;color:#8993a5;line-height:1.8}
.source-name{font-size:12px;color:#546784}
.geometry-grid{display:grid;grid-template-columns:1fr 1fr;gap:0 10px}
.property-actions{display:flex;flex-wrap:wrap;gap:6px;margin-top:8px}
.component-inspector :deep(.el-form-item__label){font-size:13px;color:#667085}.component-inspector :deep(.el-input__wrapper),.component-inspector :deep(.el-select__wrapper){min-height:35px;font-size:13px}.component-inspector :deep(.el-input-number){max-width:100%}.component-inspector :deep(.el-button){font-size:12px}.component-inspector :deep(.el-tabs__nav){width:100%}.component-inspector :deep(.el-tabs__item){flex:1;padding:0 12px}.component-inspector :deep(.el-tabs__nav-wrap:after){height:1px;background:#e6ebf3}.inspector-section-title{font-size:14px;font-weight:650;color:#182230;margin:2px 0 20px}.inline-switch{display:flex;align-items:center;justify-content:space-between}.inline-switch :deep(.el-form-item__label){margin-bottom:0!important;padding:0!important}.inline-switch :deep(.el-form-item__content){flex:none}.title-align-control{display:flex;width:100%}.title-align-control :deep(.el-radio-button){flex:1}.title-align-control :deep(.el-radio-button__inner){width:100%;padding:9px 8px}.component-inspector :deep(.format-editor),.component-inspector :deep(.metric-style-editor){padding-top:20px;border-top:1px solid #e6ebf3}.component-inspector :deep(.heading){font-size:13px}.component-inspector :deep(.hint){font-size:12px;line-height:1.8}.text-color-editor{display:flex;align-items:center;gap:8px;width:100%}.text-color-editor .el-input{flex:1;min-width:0}.text-color-editor .el-button{flex-shrink:0}.text-color-swatches{display:flex;gap:7px;width:100%;margin-top:9px}.text-color-swatches button{width:19px;height:19px;border:1px solid #CBD5E1;border-radius:4px;cursor:pointer}.text-color-swatches button:focus-visible{outline:2px solid #3563E9;outline-offset:2px}
.asset-upload{display:block;position:relative;padding:10px;border:1px solid #CBD5E1;border-radius:6px;color:#3563E9;cursor:pointer;font-size:13px}.asset-upload input{position:absolute;inset:0;width:100%;opacity:0;cursor:pointer}
</style>
