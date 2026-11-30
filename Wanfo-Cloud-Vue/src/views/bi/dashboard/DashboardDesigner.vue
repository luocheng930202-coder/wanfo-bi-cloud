<template>
  <div class="designer" v-loading="initializing">
    <header class="designer-header">
      <div class="document-heading">
        <el-button text :icon="ArrowLeft" aria-label="返回看板列表" @click="router.push('/bi-admin/dashboard')" />
        <el-icon class="brand-mark"><Histogram /></el-icon>
        <el-input v-model="document.name" maxlength="200" aria-label="看板名称" placeholder="未命名看板" class="document-name" :disabled="busy || preview" />
        <span class="save-state" :class="{unsaved:dirty}"><el-icon><Cloudy /></el-icon>{{ dirty ? '未保存' : '已保存' }}</span>
      </div>
      <nav v-if="!preview" class="insert-strip" aria-label="添加组件">
        <button type="button" :disabled="busy || full" @click="chooseChart('chart')"><el-icon><Histogram /></el-icon><span>图表</span></button>
        <button type="button" :disabled="busy || full" @click="chooseChart('kpi')"><el-icon><DataAnalysis /></el-icon><span>指标</span></button>
        <button type="button" :disabled="busy" @click="interactionOpen=true"><el-icon><Filter /></el-icon><span>查询</span></button>
        <button type="button" :disabled="busy || full" @click="addStatic('text')"><el-icon><EditPen /></el-icon><span>文本</span></button>
        <el-dropdown trigger="click" :disabled="busy || full" @command="v=>v==='video'?addVideo():addStatic('image')"><button type="button" :disabled="busy || full"><el-icon><Picture /></el-icon><span>媒体</span></button><template #dropdown><el-dropdown-menu><el-dropdown-item command="image">图片 / 动态图片</el-dropdown-item><el-dropdown-item command="video">视频 / 视频背景</el-dropdown-item></el-dropdown-menu></template></el-dropdown>
        <el-dropdown trigger="click" :disabled="busy" @command="handleMoreInsert">
          <button type="button" :disabled="busy"><el-icon><Grid /></el-icon><span>更多</span></button>
          <template #dropdown><el-dropdown-menu>
            <el-dropdown-item command="video" :disabled="full">视频</el-dropdown-item><el-dropdown-item command="model" :disabled="full">真实GLB模型</el-dropdown-item><el-dropdown-item command="clock" :icon="Timer" :disabled="full">时钟</el-dropdown-item>
            <el-dropdown-item command="scene3d" :icon="TrendCharts" :disabled="full">3D 场景</el-dropdown-item>
            <el-dropdown-item v-if="screen" command="container" :icon="Files" :disabled="full">容器</el-dropdown-item>
            <el-dropdown-item v-if="screen" command="border" :icon="FullScreen" :disabled="full">边框</el-dropdown-item>
            <el-dropdown-item v-if="screen" command="line" :icon="Minus" :disabled="full">分割线</el-dropdown-item>
            <el-dropdown-item command="library" :icon="Menu" divided>打开组件库</el-dropdown-item>
          </el-dropdown-menu></template>
        </el-dropdown>
        <button type="button" :class="{active:leftOpen && leftTab==='materials'}" @click="openLeft('materials')"><el-icon><PictureFilled /></el-icon><span>素材</span></button>
      </nav>
      <div class="header-actions">
        <el-button text :icon="RefreshLeft" :disabled="busy || !canUndo || preview" aria-label="撤销" title="撤销 Ctrl+Z" @click="undo" />
        <el-button text :icon="RefreshRight" :disabled="busy || !canRedo || preview" aria-label="重做" title="重做 Ctrl+Shift+Z" @click="redo" />
        <el-button :icon="VideoPlay" :disabled="busy" @click="togglePreview">{{ preview ? '返回编辑' : '交互预览' }}</el-button>
        <el-dropdown trigger="click" :disabled="busy || preview" @command="handleDocumentCommand">
          <el-button :disabled="busy || preview">更多<el-icon class="el-icon--right"><ArrowDown /></el-icon></el-button>
          <template #dropdown><el-dropdown-menu>
            <el-dropdown-item command="export" :icon="Download">导出模板</el-dropdown-item><el-dropdown-item v-if="screen" command="export-block" :disabled="!selectedKeys.length">导出所选业务区块</el-dropdown-item><el-dropdown-item v-if="screen" command="import-block">导入业务区块</el-dropdown-item>
            <el-dropdown-item command="interaction" :icon="Filter">筛选与联动</el-dropdown-item>
            <el-dropdown-item command="page" :icon="Setting">{{ screen ? '大屏属性' : '看板属性' }}</el-dropdown-item>
          </el-dropdown-menu></template>
        </el-dropdown>
        <el-button :disabled="busy || !dirty" :loading="saving" @click="save">保存</el-button>
        <el-button v-if="canPublish" type="primary" :icon="Promotion" :disabled="busy" @click="publish">发布</el-button>
      </div>
    </header>
    <el-alert v-if="error" :title="error" type="error" :closable="true" @close="error=''" />
    <div class="workspace" :class="{'is-preview':preview,'is-narrow':narrow,'layers-open':leftOpen,'inspector-closed':!inspectorOpen}">
      <nav v-if="!preview" class="asset-rail" aria-label="编辑工具">
        <button type="button" :class="{active:leftOpen && leftTab==='library'}" :aria-pressed="leftOpen && leftTab==='library'" aria-label="组件库" title="组件库" @click="openLeft('library')"><el-icon><Menu /></el-icon></button>
        <button type="button" :class="{active:leftOpen && leftTab==='layers'}" :aria-pressed="leftOpen && leftTab==='layers'" aria-label="图层面板" title="图层" @click="openLeft('layers')"><el-icon><Grid /></el-icon></button>
        <button type="button" :class="{active:leftOpen && leftTab==='materials'}" :aria-pressed="leftOpen && leftTab==='materials'" aria-label="素材库" title="素材" @click="openLeft('materials')"><el-icon><Picture /></el-icon></button>
        <button type="button" :class="{active:propertyTab==='page' && inspectorOpen}" aria-label="看板属性" title="看板属性" @click="propertyTab='page';inspectorOpen=true"><el-icon><Setting /></el-icon></button>
        <button type="button" :class="{active:inspectorOpen}" :aria-pressed="inspectorOpen" aria-label="属性面板" title="属性面板" @click="inspectorOpen=!inspectorOpen"><el-icon><Operation /></el-icon></button>
      </nav>
      <aside v-if="!preview && leftOpen" class="left-dock" :aria-label="leftTab==='library'?'组件库':leftTab==='materials'?'素材库':'图层管理'">
        <div class="left-dock-heading">
          <strong>{{ leftTab==='library'?'组件库':leftTab==='materials'?'素材库':'图层管理' }}</strong>
          <div class="left-tabs" role="tablist">
            <button type="button" role="tab" :aria-selected="leftTab==='library'" :class="{active:leftTab==='library'}" @click="leftTab='library'">组件</button>
            <button type="button" role="tab" :aria-selected="leftTab==='layers'" :class="{active:leftTab==='layers'}" @click="leftTab='layers'">图层</button>
            <button type="button" role="tab" :aria-selected="leftTab==='materials'" :class="{active:leftTab==='materials'}" @click="leftTab='materials'">素材</button>
          </div>
          <el-button text :icon="Close" aria-label="关闭侧栏" @click="leftOpen=false" />
        </div>
        <template v-if="leftTab==='library'">
          <div class="library-scroll">
            <section class="library-group">
              <h3>常用组件</h3>
              <div class="library-grid">
                <button type="button" :disabled="busy || full" @click="chooseChart('chart')"><el-icon><Histogram /></el-icon><span>图表</span></button>
                <button type="button" :disabled="busy || full" @click="chooseChart('kpi')"><el-icon><DataAnalysis /></el-icon><span>指标</span></button>
                <button type="button" :disabled="busy" @click="interactionOpen=true"><el-icon><Filter /></el-icon><span>查询</span></button>
                <button type="button" :disabled="busy || full" @click="addStatic('text')"><el-icon><EditPen /></el-icon><span>文本</span></button>
                <button type="button" :disabled="busy || full" @click="addStatic('image')"><el-icon><Picture /></el-icon><span>媒体</span></button>
                <button type="button" :disabled="busy || full" @click="addClock()"><el-icon><Timer /></el-icon><span>时钟</span></button>
                <button type="button" :disabled="busy || full" @click="addScene3D()"><el-icon><TrendCharts /></el-icon><span>3D</span></button>
                <button v-if="screen" type="button" :disabled="busy || full" @click="addContainer()"><el-icon><Files /></el-icon><span>容器</span></button>
                <button type="button" :disabled="busy" @click="openLeft('materials')"><el-icon><PictureFilled /></el-icon><span>素材</span></button>
              </div>
            </section>
            <section v-if="screen" class="library-group">
              <h3>边框预设</h3>
              <div class="library-grid compact">
                <button v-for="preset in borderPresets" :key="preset.id" type="button" :disabled="busy || full" @click="addBorderPreset(preset)"><el-icon><FullScreen /></el-icon><span>{{ preset.label }}</span></button>
              </div>
              <h3>分割线</h3>
              <div class="library-grid compact">
                <button v-for="preset in linePresets" :key="preset.id" type="button" :disabled="busy || full" @click="addLinePreset(preset)"><el-icon><Minus /></el-icon><span>{{ preset.label }}</span></button>
              </div>
            </section>
            <section v-if="screen" class="library-group">
              <h3>内置边框</h3>
              <div class="builtin-thumbs">
                <button v-for="m in builtinBoards" :key="m.id" type="button" class="builtin-thumb" :disabled="busy || full" :title="m.label" @click="addBuiltin(m)"><img :src="m.image" :alt="m.label"/><span>{{ m.label }}</span></button>
              </div>
              <h3>内置图形</h3>
              <div class="builtin-thumbs">
                <button v-for="m in builtinShapes" :key="m.id" type="button" class="builtin-thumb" :disabled="busy || full" :title="m.label" @click="addBuiltin(m)"><img :src="m.image" :alt="m.label"/><span>{{ m.label }}</span></button>
              </div>
            </section>
            <section class="library-group">
              <h3>图标包</h3>
              <div class="icon-pack">
                <button v-for="icon in iconPack" :key="icon.id" type="button" class="icon-chip" :style="{background:icon.bg}" :disabled="busy || full" :title="icon.label" @click="addIcon(icon)">{{ icon.glyph }}</button>
              </div>
            </section>
          </div>
        </template>
        <template v-else-if="leftTab==='materials'">
          <DashboardMaterialDock :active="leftTab==='materials'" :disabled="busy" @select="applyMaterial"/>
        </template>
        <template v-else>
          <div class="layer-toolbar">
            <el-button text :type="multiSelect?'primary':undefined" @click="multiSelect=!multiSelect">{{ multiSelect?'多选中':'多选' }}</el-button>
            <el-button text :disabled="!document.panels.length" @click="selectAll">全选</el-button>
          </div>
          <div class="layer-area" :class="{active:true}">
            <div class="layer-area-head">
              <span>{{ screen ? '大屏区域' : '画布区域' }}</span>
              <em>{{ document.panels.length }}</em>
            </div>
            <div class="layer-list">
              <p v-if="!document.panels.length" class="rail-empty">添加组件后会显示在这里</p>
              <div v-for="entry in layerItems" :key="entry.panel.key" :class="['layer-row', {active:selectedKeys.includes(entry.panel.key), nested:!!entry.panel.parentKey}]">
                <button v-if="entry.panel.componentType==='container'" type="button" class="layer-collapse" :aria-label="(collapsedContainers.includes(entry.panel.key)?'展开':'收起')+entry.panel.title" @click="toggleContainer(entry.panel.key)"><el-icon><ArrowRight v-if="collapsedContainers.includes(entry.panel.key)" /><ArrowDown v-else /></el-icon></button>
                <span v-else class="layer-spacer"/>
                <el-icon class="layer-type"><component :is="layerIcon(entry.panel)" /></el-icon>
                <button type="button" class="layer-item" :aria-label="'选择图层 '+(entry.panel.title || '未命名组件')" :aria-pressed="selectedKeys.includes(entry.panel.key)" @click="selectPanel(entry.panel.key,$event.ctrlKey || $event.metaKey || $event.shiftKey)">
                  <span>{{ entry.panel.title || '未命名组件' }}</span>
                  <em v-if="isUnbound(entry.panel)" class="layer-unbound">未绑</em>
                </button>
                <button type="button" class="layer-action" :aria-label="entry.panel.locked?'解锁':'锁定'" :disabled="busy" @click="toggleLayerLock(entry.panel.key)"><el-icon><Lock v-if="entry.panel.locked" /><Unlock v-else /></el-icon></button>
                <button v-if="screen" type="button" class="layer-action" :aria-label="entry.panel.hidden?'显示':'隐藏'" :disabled="busy || entry.panel.locked" @click="toggleLayerHidden(entry.panel.key)"><el-icon><Hide v-if="entry.panel.hidden" /><View v-else /></el-icon></button>
              </div>
            </div>
          </div>
        </template>
      </aside>
      <main class="stage">
        <DashboardDraftPreview v-if="preview" :definition="document" :id="id" :version="version"/>
        <div v-if="!preview && selected" class="selection-toolbar">
          <span>{{ selectedKeys.length>1 ? '已选 '+selectedKeys.length+' 项' : selected.title }}</span>
          <template v-if="selectedKeys.length>1">
            <el-button text :disabled="busy || hasLocked || chosen.some(p=>p.groupKey || p.parentKey || p.componentType==='container')" @click="alignSelected('left')">左齐</el-button>
            <el-button text :disabled="busy || hasLocked || chosen.some(p=>p.groupKey || p.parentKey || p.componentType==='container')" @click="alignSelected('top')">顶齐</el-button>
            <el-button text :disabled="busy || hasLocked || chosen.some(p=>p.groupKey || p.parentKey || p.componentType==='container')" @click="distributeSelected('horizontal')">水平分布</el-button>
          </template>
          <el-button text :icon="CopyDocument" :disabled="busy || full || hasLocked" aria-label="复制所选" title="复制 Ctrl+D" @click="duplicate" />
          <el-button text :icon="hasLocked ? Unlock : Lock" :disabled="busy" :aria-label="hasLocked?'解锁所选':'锁定所选'" @click="toggleLock" />
          <el-dropdown trigger="click" :disabled="busy" @command="handleSelectionCommand"><el-button text :icon="MoreFilled" aria-label="所选组件更多操作" /><template #dropdown><el-dropdown-menu>
            <el-dropdown-item v-if="selected?.chartId" command="refresh" :icon="RefreshRight">刷新组件数据</el-dropdown-item>
            <el-dropdown-item v-if="screen" command="hidden" :disabled="hasLocked">{{chosen.every(p=>p.hidden)?'显示所选':'隐藏所选'}}</el-dropdown-item>
            <el-dropdown-item v-if="screen" command="group" :disabled="hasLocked || chosen.length<2 || chosen.some(p=>p.groupKey || p.parentKey || p.componentType==='container')">组合</el-dropdown-item>
            <el-dropdown-item v-if="screen" command="ungroup" :disabled="hasLocked || !chosen.some(p=>p.groupKey)">解组</el-dropdown-item>
            <el-dropdown-item v-if="screen" command="top" :disabled="hasLocked">置顶</el-dropdown-item>
            <el-dropdown-item v-if="screen" command="bottom" :disabled="hasLocked">置底</el-dropdown-item>
            <el-dropdown-item command="remove" :icon="Delete" :disabled="hasLocked" divided>删除所选</el-dropdown-item>
          </el-dropdown-menu></template></el-dropdown>
        </div>
        <div v-if="!preview" class="canvas-area" @click.self="clearSelection">
          <div v-if="!document.panels.length" class="canvas-empty"><el-icon class="empty-icon"><DataAnalysis /></el-icon><h2>从一个组件开始</h2><p>添加图表与指标，再用文本和图片讲清数据背后的信息。</p><el-button type="primary" :disabled="busy" @click="chooseChart('chart')">添加第一个图表</el-button></div>
          <DashboardCanvas v-else class="bi-cover-source" data-cover="board" compact @zoom="canvasZoom=$event" :scene="document.scene" :zoom="canvasZoom" :panels="document.panels" :appearance="document.appearance" :disabled="busy || (selectedKeys.length>1 && !selectedGroup && !containerRoot)" :readonly="preview" :selected-key="selectedKey" :selected-keys="selectedKeys" @select="selectPanel" @change="applyLayout"><template #default="{panel}"><DashboardCard :asset-dashboard-id="id" asset-draft :data-bound="!!panel.chartId" :title="panel.title" :component-type="panel.componentType" :content="panel.content" :panel-style="panel.style" :appearance="document.appearance" :payload="payloads[panel.key]" :error="panelErrors[panel.key]" :loading="panelLoading[panel.key]" :editable="!preview" :disabled="busy || panel.locked" @remove="removePanel(panel.key)" @refresh="refreshPanel(panel.key)"/></template></DashboardCanvas>
        </div>
      </main>
      <component :is="narrow ? 'el-drawer' : 'aside'" v-if="!preview && (narrow || inspectorOpen)" v-bind="narrow ? { modelValue: inspectorOpen, 'onUpdate:modelValue': (v:boolean)=>inspectorOpen=v, direction:'rtl', size:'min(360px, 92vw)', withHeader:false, class:'inspector-drawer' } : { class:['inspector', {'mobile-open':inspectorOpen}] }">
        <div class="inspector-shell">
        <div class="inspector-context">
          <el-select v-model="propertyTab" aria-label="属性范围"><el-option label="组件" value="component"/><el-option :label="screen?'大屏':'看板'" value="page"/></el-select>
          <span :title="selected?.title || document.name"><el-icon><component :is="selected ? layerIcon(selected) : Setting" /></el-icon>{{ propertyTab==='page' ? (screen?'大屏属性':'看板属性') : selected?.title || '选择组件' }}</span>
          <el-button v-if="narrow" text :icon="Close" aria-label="关闭属性面板" @click="inspectorOpen=false" />
        </div>
        <div v-if="propertyTab==='component' && containerRoot" :key="containerFormVersion" class="property-form"><div class="property-section">容器 · {{containerRoot.title}}</div><p class="property-help">成员保留画布坐标；内边距限制成员范围。先调整容器尺寸再放入组件；不支持嵌套。</p><el-form :disabled="busy || hasLocked"><el-form-item label="容器名称"><el-input v-model="containerRoot.title" maxlength="200" aria-label="容器名称"/></el-form-item><el-form-item label="背景"><el-input :model-value="containerRoot.content!.container!.background" aria-label="容器背景" @change="v=>changeContainerStyle('background',v)"/></el-form-item><el-form-item label="边框颜色"><el-input :model-value="containerRoot.content!.container!.borderColor" aria-label="容器边框颜色" @change="v=>changeContainerStyle('borderColor',v)"/></el-form-item><el-form-item v-for="(label,key) in {stroke:'边框线宽',radius:'圆角',padding:'内边距'}" :key="key" :label="label"><el-input-number :model-value="containerRoot.content!.container![key]" :min="0" :max="key==='stroke'?12:key==='radius'?80:40" :precision="0" :aria-label="'容器'+label" @change="v=>changeContainerStyle(key,v)"/></el-form-item><el-form-item v-for="(label,key) in {x:'横向位置',y:'纵向位置',w:'宽度（像素）',h:'高度（像素）'}" :key="key" :label="label"><el-input type="number" :model-value="containerRoot[key]" :aria-label="label" @change="v=>changeGeometry(key,Number(v))"/></el-form-item></el-form><p class="property-help">可在图层面板选择内部组件并移出。选中容器时拖动画布上的“移动容器”标签整体移动。</p></div>
        <div v-else-if="propertyTab==='component' && selectedKeys.length>1" class="property-form"><div class="property-section">已选择 {{ selectedKeys.length }} 个组件</div><p class="property-help">按选择顺序，以第一个组件为对齐基准。Ctrl / Shift 点击或开启多选模式可增减选择；组合可整体拖动；解组后可单独调整尺寸。</p><div class="alignment-buttons"><el-button v-for="(label,key) in alignmentLabels" :key="key" :disabled="busy || hasLocked || chosen.some(p=>p.groupKey || p.parentKey || p.componentType==='container')" @click="alignSelected(key)">{{ label }}</el-button></div><div class="property-section">批量移动</div><p class="property-help">{{ screen?'移动步长（像素）':'移动步长（栅格）' }}</p><el-input-number v-model="moveStep" :min="1" :max="12" :precision="0" :disabled="busy || hasLocked" aria-label="批量移动步长"/><div class="alignment-buttons"><el-button :disabled="busy || hasLocked" @click="moveSelected(-moveStep,0)">向左移动</el-button><el-button :disabled="busy || hasLocked" @click="moveSelected(moveStep,0)">向右移动</el-button><el-button :disabled="busy || hasLocked" @click="moveSelected(0,-moveStep)">向上移动</el-button><el-button :disabled="busy || hasLocked" @click="moveSelected(0,moveStep)">向下移动</el-button></div><p class="property-help">方向键移动 1 格，Shift + 方向键移动 5 格。整组保持相对位置，不推挤其他组件。</p><div class="property-section">等距分布</div><div class="alignment-buttons"><el-button :disabled="busy || hasLocked || chosen.some(p=>p.groupKey || p.parentKey || p.componentType==='container') || selectedKeys.length<3" @click="distributeSelected('horizontal')">水平等距分布</el-button><el-button :disabled="busy || hasLocked || chosen.some(p=>p.groupKey || p.parentKey || p.componentType==='container') || selectedKeys.length<3" @click="distributeSelected('vertical')">垂直等距分布</el-button></div><p class="property-help">至少选择 3 个组件，固定该方向两端外边缘；整数栅格下间距最多相差 1 格。</p><p v-if="hasLocked" class="property-help">包含锁定组件，请先解锁再调整布局、复制或删除。</p><el-button :disabled="busy" @click="toggleLock">{{ hasLocked?'解锁所选':'锁定所选' }}</el-button></div>
        <div v-else-if="propertyTab==='component' && selected" class="selected-property-form">
          <DashboardComponentInspector :key="selected.key" :panel="selected" :appearance="document.appearance!" :screen="screen" :disabled="busy || selected.locked" :duplicate-disabled="full || hasLocked" :chart-name="selected.chartId?chartName(selected.chartId):''" :kind="document.kind" :layout="document.layout" :scene="document.scene" :dashboard-id="id" :version="version" :containers="availableContainers" v-model:target-container="targetContainer" :metric-keys="payloads[selected!.key]?.presentation.metrics || []" @patch="patchSelected" @geometry="changeGeometry" @layer="layer" @duplicate="duplicate" @remove="removeSelected" @replace-chart="chooseChart(selected.componentType==='kpi'?'kpi':selected.componentType==='scene3d'?'scene3d':'chart',true)" @chart-config="(c,p)=>applyChartConfig(selected!.key,c,p)" @open-interaction="interactionOpen=true" @attach="attachSelected" @detach="detachSelected">
            <template #image>
              <el-button :disabled="busy || selected.locked" @click="openLeft('materials')">从左侧素材库选择</el-button>
              <img v-if="selected.content?.image" :src="selected.content.image" alt="当前组件图片" class="image-thumbnail"/>
              <label class="upload-button"><el-icon><Upload/></el-icon>选择本地图片<input type="file" :accept="imageAccept" :disabled="busy" @change="uploadImage"/></label>
            </template>
          </DashboardComponentInspector>
        </div>
        <div v-else-if="propertyTab==='component'" class="inspector-empty"><el-icon><Aim/></el-icon><strong>选择画布上的组件</strong><p>在这里调整内容、样式和布局</p><el-button text type="primary" @click="propertyTab='page'">查看看板属性</el-button></div>
        <div v-else class="property-form"><p class="property-help">主题作用于整个看板，保存草稿后发布生效。</p><el-form :disabled="busy"><template v-if="screen && document.scene"><el-form-item label="画布预设"><el-select placeholder="等比调整画布与组件" aria-label="画布尺寸预设" @change="applyCanvasPreset"><el-option label="全高清 · 1920 × 1080" value="1920x1080"/><el-option label="4K · 3840 × 2160" value="3840x2160"/><el-option label="超宽 · 3840 × 1080" value="3840x1080"/><el-option label="双4K · 7680 × 2160" value="7680x2160"/></el-select><small>等比缩放组件并居中，保留布局；可撤销。</small></el-form-item><el-form-item label="设计宽度（像素）"><el-input-number v-model="document.scene.width" :min="320" :max="8192" :precision="0" aria-label="大屏设计宽度"/></el-form-item><el-form-item label="设计高度（像素）"><el-input-number v-model="document.scene.height" :min="240" :max="8192" :precision="0" aria-label="大屏设计高度"/></el-form-item><el-form-item label="适配方式"><el-select v-model="document.scene.fit" aria-label="大屏适配方式"><el-option value="contain" label="等比适配"/><el-option value="width" label="宽度适配"/><el-option value="none" label="原始尺寸"/></el-select></el-form-item><el-form-item label="自动刷新（秒）"><el-input-number v-model="document.scene.refreshSeconds" :min="0" :max="3600" :precision="0" :step="10" aria-label="大屏自动刷新秒数"/><span class="property-help">0关闭；启用时10至3600秒，仅交互预览与发布查看生效。</span></el-form-item><el-form-item label="编辑缩放（不保存）"><el-input-number v-model="canvasZoom" :min="25" :max="400" :step="25" aria-label="大屏编辑缩放"/></el-form-item></template><DashboardAppearanceEditor v-model="document.appearance"/></el-form><el-divider/><div class="property-section">筛选与联动</div><p class="property-help">将控件绑定到目标字段，通过发布版本统一控制查看端交互。</p><el-button :disabled="busy" @click="interactionOpen=true">配置筛选与联动</el-button></div>
        </div>
      </component>
    </div>
    <footer class="designer-status"><span>{{ preview?'交互预览':selected?('已选中：'+selected.title):'选择组件开始编辑' }}<em v-if="!preview && unboundCount" class="unbound-hint"> · {{ unboundCount }} 个数据组件待绑定</em></span><span>{{ dirty?'草稿有修改，保存后再发布':savedAt?'保存于 '+savedAt:'草稿已加载' }} · 编辑历史 {{ historyLabel }}</span></footer>
    <DashboardTemplateExport v-if="exportTemplateOpen" v-model="exportTemplateOpen" :definition="document" :types="templateChartTypes"/>
    <el-dialog v-model="chartDialog" :title="replacing?(addingType==='scene3d'?'绑定三维图表数据':'更换绑定图表'):addingType==='kpi'?'添加指标卡':'添加图表'" width="min(620px,calc(100vw - 24px))"><el-input v-model="chartSearch" placeholder="搜索已有图表" clearable aria-label="搜索可用图表"/><div class="chart-choices"><button v-for="c in filteredCharts" :key="c.id" @click="insertChart(c)"><el-icon class="choice-symbol"><DataAnalysis v-if="addingType==='kpi' || addingType==='scene3d'"/><Histogram v-else/></el-icon><span><strong>{{ c.name }}</strong><small>{{ c.type }} · 数据集 #{{ c.datasetId }}</small></span><el-icon><Plus/></el-icon></button><el-empty v-if="!filteredCharts.length" description="暂无可用图表，请先在图表管理中创建" :image-size="72"/></div></el-dialog>
    <input ref="blockInput" type="file" accept=".json" hidden @change="importBlock"/>
    <el-drawer v-model="interactionOpen" title="看板筛选与图表联动" size="min(800px,100vw)" :before-close="closeInteraction"><el-form :disabled="busy"><DashboardInteractionEditor v-if="document.interaction" :model-value="document.interaction" :panels="document.panels.filter(p=>!p.hidden)"/></el-form><template #footer><el-button type="primary" @click="interactionOpen=false">完成配置</el-button></template></el-drawer>
  </div>
</template>
<script setup lang="ts" name="BiDashboardDesigner">
import {exportComponentBlock,importComponentBlock} from '@/utils/biComponentBlocks'
import {computed,reactive,ref,watch,nextTick,onMounted,onBeforeUnmount} from 'vue'
import {useRoute,useRouter,onBeforeRouteLeave} from 'vue-router'
import {ElMessage,ElMessageBox} from 'element-plus'
import {ArrowLeft,RefreshLeft,RefreshRight,Promotion,Setting,Picture,PictureFilled,Upload,Aim,Plus,Histogram,Cloudy,VideoPlay,ArrowDown,ArrowRight,Download,Filter,Grid,EditPen,FullScreen,Operation,Close,Lock,Unlock,Hide,View,Files,Minus,DataAnalysis,CopyDocument,MoreFilled,Delete,TrendCharts,Document,Folder,Menu,Timer} from '@element-plus/icons-vue'
import {checkPermi} from '@/utils/permission'
import {uploadStagingAsset} from '@/api/bi/asset'
import {trackStagingAsset,flushStagingAssets} from '@/utils/biStagingAssets'
import {previewDashboard,getDashboardDraft,saveDashboard,publishDashboard,type DashboardDefinition,type Panel,type ComponentType,type PanelResult,type PanelChartConfig} from '@/api/bi/dashboard'
import { captureResourceCover } from '@/utils/biLayoutCover'
import { saveResourceCover } from '@/api/bi/resourceCover'
import {listCharts,type ChartSummary} from '@/api/bi/chart'
import {DASHBOARD_PANEL_LIMIT,validateDashboardBudget,normalizeDashboard} from '@/utils/biPresentation'
import {parseTemplateStyleDraft} from '@/utils/biTemplateStyleDraft'
import {runPanelQueue} from '@/utils/biPanelQueue'
import {DocumentHistory} from '@/utils/biHistory'
import {attachPanels,detachPanels,editContainer} from '@/utils/biContainers'
import {validateContainerLayout} from '@/utils/biPresentation'
import {expandedSelection,groupPanels,ungroupPanels,reorderLayers,setPanelsHidden} from '@/utils/biLayers'
import {alignPanels,movePanels,distributePanels,validLayout,gridBounds,type Alignment} from '@/utils/biLayout'
import {borderPresets,linePresets,type BorderPreset,type LinePreset} from '@/utils/biDecorationPresets'
import {iconPack,iconPngDataUrl,type IconPackItem} from '@/utils/biIconPack'
import {builtinBoards,builtinShapes,type BuiltinMaterial} from '@/utils/biBuiltinMaterials'
import {IMAGE_ACCEPT,readImageFileAsDataUrl} from '@/utils/biImageDataUrl'
import DashboardTemplateExport from './DashboardTemplateExport.vue'
import DashboardMaterialDock from './DashboardMaterialDock.vue'
import DashboardDraftPreview from './DashboardDraftPreview.vue'
import DashboardCanvas from './DashboardCanvas.vue'
import DashboardCard from './DashboardCard.vue'
import DashboardAppearanceEditor from './DashboardAppearanceEditor.vue'
import DashboardInteractionEditor from './DashboardInteractionEditor.vue'
import DashboardComponentInspector from './DashboardComponentInspector.vue'
const route=useRoute(),router=useRouter()
const document=reactive<DashboardDefinition>(normalizeDashboard(route.query.kind==='screen'?{schemaVersion:1,name:'未命名大屏',kind:'screen',layout:'absolute',scene:{width:1920,height:1080,fit:'contain'},panels:[]}:{schemaVersion:1,name:'未命名看板',panels:[]}))
const id=ref<number>(),version=ref<number>(),selectedKey=ref(''),charts=ref<ChartSummary[]>([]),initializing=ref(true),saving=ref(false),loading=ref(false),preview=ref(false),error=ref(''),savedAt=ref('')
const exportTemplateOpen=ref(false),templateChartTypes=computed(()=>Object.fromEntries(document.panels.map(p=>[p.key,p.chartConfig?.type || charts.value.find(c=>c.id===p.chartId)?.type || 'table'])))
const loadFailed=ref(false),resourceActions=ref<string[]>([])
const busy=computed(()=>initializing.value || saving.value || loading.value || loadFailed.value),full=computed(()=>document.panels.length>=DASHBOARD_PANEL_LIMIT),selected=computed(()=>document.panels.find(p=>p.key===selectedKey.value))
const selectedKeys=ref<string[]>([]),multiSelect=ref(false)
const chosen=computed(()=>selectedKeys.value.map(k=>document.panels.find(p=>p.key===k)).filter((p):p is Panel=>!!p)),hasLocked=computed(()=>chosen.value.some(p=>p.locked))
const canvasZoom=ref(100),screen=computed(()=>document.kind==='screen'),bounds=computed(()=>document.scene?{width:document.scene.width,height:document.scene.height,minimum:20,maxHeight:document.scene.height,allowOverlap:true}:gridBounds)
const selectedGroup=computed(()=>chosen.value.length>1 && !!chosen.value[0].groupKey && chosen.value.every(p=>p.groupKey===chosen.value[0].groupKey))
const containerRoot=computed(()=>selected.value?.componentType==='container' && chosen.value.every(p=>p.key===selected.value!.key || p.parentKey===selected.value!.key)?selected.value:undefined)
const containerFormVersion=ref(0),targetContainer=ref(''),availableContainers=computed(()=>document.panels.filter(p=>p.componentType==='container' && !p.hidden && !p.locked && !selectedKeys.value.includes(p.key)))
watch(availableContainers,items=>{if(!items.some(p=>p.key===targetContainer.value))targetContainer.value=''})
const moveStep=ref(1)
const alignmentLabels={left:'左对齐',center:'水平居中',right:'右对齐',top:'顶对齐',middle:'垂直居中',bottom:'底对齐'}
const propertyTab=ref('component'),leftOpen=ref(true),leftTab=ref<'library'|'layers'|'materials'>('layers'),inspectorOpen=ref(true),narrow=ref(false),interactionOpen=ref(false),chartDialog=ref(false),chartSearch=ref(''),addingType=ref<'chart'|'kpi'|'scene3d'>('chart'),replacing=ref(false)
const imageAccept=IMAGE_ACCEPT
const unboundCount=computed(()=>document.panels.filter(p=>isUnbound(p) && !p.hidden).length)
function isUnbound(p:Panel){const t=String(p.componentType||'chart');if(t==='chart'||t==='kpi')return !p.chartId;if(t==='scene3d'){const mode=p.content?.scene3d?.mode;return (mode==='map'||mode==='chart') && !p.chartId}return false}
function openLeft(tab:'library'|'layers'|'materials'){if(leftOpen.value && leftTab.value===tab){leftOpen.value=false;return}leftTab.value=tab;leftOpen.value=true}
const collapsedContainers=ref<string[]>([])
const layerItems=computed(()=>{
  const items:{panel:Panel}[]=[]
  for(const panel of document.panels.filter(p=>!p.parentKey)) {
    items.push({panel})
    if(!collapsedContainers.value.includes(panel.key)) for(const child of document.panels.filter(p=>p.parentKey===panel.key)) items.push({panel:child})
  }
  for(const panel of document.panels.filter(p=>p.parentKey && !document.panels.some(parent=>parent.key===p.parentKey))) items.push({panel})
  return items
})
function toggleContainer(key:string){collapsedContainers.value=collapsedContainers.value.includes(key)?collapsedContainers.value.filter(k=>k!==key):[...collapsedContainers.value,key]}
function layerIcon(panel:Panel){
  const type=panel.componentType || 'chart'
  if(type==='chart') return templateChartTypes.value[panel.key]==='line'?TrendCharts:Histogram
  return {kpi:DataAnalysis,scene3d:DataAnalysis,video:Picture,text:Document,image:Picture,clock:Timer,container:Folder,border:FullScreen,line:Minus}[type] || Histogram
}
const blockInput=ref<HTMLInputElement>()
function exportBlock(){try{const data=exportComponentBlock(document,selectedKeys.value),blob=new Blob([JSON.stringify(data,null,2)],{type:'application/json'}),url=URL.createObjectURL(blob),link=window.document.createElement('a');link.href=url;link.download='业务区块.block.json';link.click();setTimeout(()=>URL.revokeObjectURL(url),1000);ElMessage.info('区块保留布局和样式；图表需重新绑定，视频和GLB需重新选择已授权素材')}catch(e){ElMessage.warning(e instanceof Error?e.message:'区块导出失败')}}
async function importBlock(event:Event){const input=event.target as HTMLInputElement,file=input.files?.[0];input.value='';if(!file||busy.value)return;if(file.size>2*1024*1024){ElMessage.warning('区块文件最多2MB');return}try{const panels=importComponentBlock(await file.text(),document),next=[...document.panels,...panels];validateContainerLayout(next,document.kind);flush();document.panels=next;selectedKeys.value=panels.map(p=>p.key);selectedKey.value=panels[0]?.key || '';propertyTab.value='component';leftOpen.value=true;leftTab.value='layers';flush();ElMessage.info('业务区块已加入草稿，数据组件需重新绑定；尚未保存')}catch(e){ElMessage.warning(e instanceof Error?e.message:'业务区块导入失败')}}
function handleDocumentCommand(command:string){if(busy.value || preview.value)return;if(command==='export')exportTemplateOpen.value=true;if(command==='export-block')exportBlock();if(command==='import-block')blockInput.value?.click();if(command==='interaction')interactionOpen.value=true;if(command==='page'){propertyTab.value='page';inspectorOpen.value=true}}
function handleMoreInsert(command:string){if(busy.value || preview.value)return;if(command==='library'){openLeft('library');return}if(command==='interaction'){interactionOpen.value=true;return}if(full.value)return;if(command==='video')addVideo();if(command==='model')addModel();if(command==='clock')addClock();if(command==='scene3d')addScene3D();if(command==='container')addContainer();if(command==='border' || command==='line')addDecoration(command)}
function handleSelectionCommand(command:string){if(busy.value)return;if(command==='refresh' && selected.value?.chartId){refreshPanel(selected.value.key);return}if(command==='hidden' && !hasLocked.value)toggleHidden();if(command==='group')groupSelected();if(command==='ungroup')ungroupSelected();if(command==='top' || command==='bottom')orderSelected(command);if(command==='remove' && !hasLocked.value)removeSelected()}
function toggleLayerLock(key:string){const p=document.panels.find(v=>v.key===key);if(!p || busy.value)return;if(p.parentKey){const parent=document.panels.find(v=>v.key===p.parentKey);if(parent?.locked){ElMessage.warning('请先解锁容器');return}}flush();p.locked=!p.locked;flush()}
function toggleLayerHidden(key:string){if(busy.value)return;const p=document.panels.find(v=>v.key===key);if(!p || p.locked)return;try{const next=setPanelsHidden(document.panels,[key],!p.hidden,document.interaction);flush();document.panels=next;flush();const updated=document.panels.find(v=>v.key===key);requests[key]=(requests[key]||0)+1;panelLoading[key]=false;delete payloads[key];if(updated && !updated.hidden && updated.chartId)refreshPanel(key)}catch(e){ElMessage.warning(e instanceof Error?e.message:'图层显示调整失败')}}
let media:MediaQueryList|undefined
function syncNarrow(){const previous=narrow.value;narrow.value=!!media?.matches;if(narrow.value && !previous){inspectorOpen.value=false;leftOpen.value=false}else if(!narrow.value && previous){inspectorOpen.value=true;leftOpen.value=true}}
function patchSelected(p:Partial<Panel>){if(!selected.value || busy.value || selected.value.locked)return;Object.assign(selected.value,p)}
const filteredCharts=computed(()=>charts.value.filter(c=>c.name.toLowerCase().includes(chartSearch.value.toLowerCase())))
const canPublish=computed(()=>checkPermi(['bi:dashboard:publish']) && (!id.value || resourceActions.value.includes('publish')))
const payloads=reactive<Record<string,PanelResult>>(Object.create(null)),panelErrors=reactive<Record<string,string>>(Object.create(null)),panelLoading=reactive<Record<string,boolean>>(Object.create(null))
const history=new DocumentHistory(50),historyTick=ref(0),baseline=ref(''),snapshot=()=>JSON.stringify(document)
const canUndo=computed(()=>{historyTick.value;return history.canUndo}),canRedo=computed(()=>{historyTick.value;return history.canRedo}),dirty=computed(()=>baseline.value!==snapshot()),historyLabel=computed(()=>canUndo.value?'可撤销':'起点')
let timer:ReturnType<typeof setTimeout>|undefined,restoring=false,epoch=0
const requests:Record<string,number>=Object.create(null)
function flush(){if(timer){clearTimeout(timer);timer=undefined}if(!restoring){history.commit(snapshot());historyTick.value++}}
watch(snapshot,()=>{if(restoring || initializing.value)return;if(timer)clearTimeout(timer);timer=setTimeout(flush,280)},{flush:'sync'})
function restore(value:string|null){if(!value)return;const previous=new Map(document.panels.map(p=>[p.key,JSON.stringify([p.chartId,p.componentType,p.chartConfig])]));restoring=true;Object.assign(document,normalizeDashboard(JSON.parse(value)));restoring=false;selectedKeys.value=selectedKeys.value.filter(k=>document.panels.some(p=>p.key===k));if(!selectedKeys.value.includes(selectedKey.value))selectedKey.value=selectedKeys.value.at(-1) || '';++epoch;for(const key of Object.keys(panelLoading))panelLoading[key]=false;for(const key of Object.keys(payloads))if(!document.panels.some(p=>p.key===key))delete payloads[key];for(const key of Object.keys(panelErrors))delete panelErrors[key];for(const p of document.panels)if(p.chartId && (previous.get(p.key)!==JSON.stringify([p.chartId,p.componentType,p.chartConfig]) || !payloads[p.key])){delete payloads[p.key];refreshPanel(p.key)}historyTick.value++}
function undo(){flush();restore(history.undo())}
function redo(){flush();restore(history.redo())}
function typeLabel(type?:ComponentType){return ({chart:'图表',kpi:'指标卡',scene3d:'3D 场景',text:'文本',image:'图片',clock:'时钟',border:'边框',line:'分割线',container:'容器',video:'视频'} as const)[type || 'chart']}
function chartName(chartId:number){return charts.value.find(c=>c.id===chartId)?.name || '已绑定图表 #'+chartId}
function selectPanel(key:string,additive=false){if(preview.value)return;const keys=expandedSelection(document.panels,[key]);if(additive || multiSelect.value){selectedKeys.value=keys.every(k=>selectedKeys.value.includes(k))?selectedKeys.value.filter(k=>!keys.includes(k)):[...new Set([...selectedKeys.value,...keys])]}else selectedKeys.value=keys;selectedKey.value=document.panels.find(p=>p.key===key)?.componentType==='container'?key:selectedKeys.value.at(-1) || '';propertyTab.value='component';if(narrow.value)inspectorOpen.value=true}
function selectAll(){if(preview.value)return;selectedKeys.value=document.panels.map(p=>p.key);selectedKey.value=selectedKeys.value.at(-1) || '';propertyTab.value='component'}
function clearSelection(){selectedKeys.value=[];selectedKey.value=''}
function toggleLock(){if(chosen.value.some(p=>p.parentKey && !selectedKeys.value.includes(p.parentKey) && document.panels.some(v=>v.key===p.parentKey && v.locked))){ElMessage.warning('请先解锁容器');return}if(busy.value || !chosen.value.length)return;flush();const lock=!hasLocked.value;for(const p of chosen.value)p.locked=lock;flush()}
function layoutCommand(operation:()=>Panel[]){if(busy.value)return;try{const next=operation();validateContainerLayout(next,document.kind);flush();document.panels=next;flush()}catch(e){ElMessage.warning(e instanceof Error?e.message:'布局调整失败')}}
function toggleHidden(){if(busy.value || !chosen.value.length)return;const hide=!chosen.value.every(p=>p.hidden);try{const next=setPanelsHidden(document.panels,selectedKeys.value,hide,document.interaction);flush();document.panels=next;flush();for(const p of chosen.value){requests[p.key]=(requests[p.key]||0)+1;panelLoading[p.key]=false;delete payloads[p.key];if(!p.hidden && p.chartId)refreshPanel(p.key)}}catch(e){ElMessage.warning(e instanceof Error?e.message:'图层显示调整失败')}}
function attachSelected(){layoutCommand(()=>attachPanels(document.panels,selectedKeys.value,targetContainer.value))}
function detachSelected(){layoutCommand(()=>detachPanels(document.panels,selectedKeys.value))}
function changeContainerStyle(field:'background'|'borderColor'|'stroke'|'radius'|'padding',value:unknown){if(!containerRoot.value || busy.value || hasLocked.value)return;layoutCommand(()=>editContainer(document.panels,containerRoot.value!.key,{...containerRoot.value!.content!.container,[field]:value}));containerFormVersion.value++}
function groupSelected(){layoutCommand(()=>groupPanels(document.panels,selectedKeys.value,crypto.randomUUID()))}
function ungroupSelected(){layoutCommand(()=>ungroupPanels(document.panels,selectedKeys.value))}
function orderSelected(direction:'top'|'bottom'){layoutCommand(()=>reorderLayers(document.panels,selectedKeys.value,direction))}
function moveSelected(dx:number,dy:number){layoutCommand(()=>movePanels(document.panels,selectedKeys.value,dx,dy,bounds.value))}
function distributeSelected(axis:'horizontal'|'vertical'){layoutCommand(()=>distributePanels(document.panels,selectedKeys.value,axis,bounds.value))}
function alignSelected(mode:Alignment){if(busy.value)return;try{const next=alignPanels(document.panels,selectedKeys.value,mode,bounds.value);flush();document.panels=next;flush()}catch(e){ElMessage.warning(e instanceof Error?e.message:'对齐失败')}}
function fits(p:Panel,ignore?:string){return validLayout([...document.panels.filter(o=>o.key!==ignore),p],bounds.value)}
function place(panel:Panel){if(screen.value){const p={...panel,x:Math.min(document.panels.length*32,bounds.value.width-panel.w),y:Math.min(document.panels.length*32,bounds.value.height-panel.h)};return fits(p)?p:null}for(let y=0;y<=120-panel.h;y++)for(let x=0;x<=12-panel.w;x++){const p={...panel,x,y};if(fits(p))return p}return null}
function insert(panel:Panel){if(full.value)return;try{validateDashboardBudget([...document.panels,panel])}catch(e){ElMessage.warning(e instanceof Error?e.message:'组件预算超限');return;}const p=place(panel);if(!p){ElMessage.warning('画布空间不足，请调整组件大小');return}flush();document.panels.push(p);selectedKey.value=p.key;selectedKeys.value=[p.key];propertyTab.value='component';if(leftTab.value!=='materials')leftTab.value='layers';leftOpen.value=true;flush();if(p.chartId)refreshPanel(p.key)}
function basePanel(type:ComponentType):Panel{return {key:crypto.randomUUID(),title:typeLabel(type),componentType:type,x:0,y:0,w:screen.value?Math.min(bounds.value.width,type==='kpi'?360:640):type==='kpi'?4:6,h:screen.value?Math.min(bounds.value.height,type==='chart'||type==='scene3d'?480:240):type==='kpi'?4:type==='chart'||type==='scene3d'?9:4,style:{showTitle:true,titleAlign:'left'}}}
function addContainer(){const p=basePanel('container');p.w=Math.min(bounds.value.width,560);p.h=Math.min(bounds.value.height,400);p.style={showTitle:false,titleAlign:'left'};p.content={container:{background:'#16243A',borderColor:'#38BDF8',stroke:1,radius:8,padding:12}};insert(p)}
function addDecoration(type:'border'|'line'){const p=basePanel(type);p.w=Math.min(bounds.value.width,type==='border'?400:500);p.h=Math.min(bounds.value.height,type==='border'?280:40);p.style={showTitle:false,titleAlign:'left'};p.content={decoration:{color:'#38BDF8',stroke:2,pattern:'solid',radius:8,direction:'horizontal'}};insert(p)}
function addBorderPreset(preset:BorderPreset){const p=basePanel('border');p.title=preset.label;p.w=Math.min(bounds.value.width,preset.w);p.h=Math.min(bounds.value.height,preset.h);p.style={showTitle:false,titleAlign:'left'};p.content={decoration:{...preset.decoration}};insert(p)}
function addLinePreset(preset:LinePreset){const p=basePanel('line');p.title=preset.label;p.w=Math.min(bounds.value.width,preset.w);p.h=Math.min(bounds.value.height,preset.h);p.style={showTitle:false,titleAlign:'left'};p.content={decoration:{...preset.decoration}};insert(p)}
function addVideo(){if(document.panels.filter(p=>p.componentType==='video').length>=2){ElMessage.warning('单屏最多2个视频');return}const p=basePanel('video');p.title='视频';p.style={showTitle:false,titleAlign:'left'};p.content={media:{fit:'cover',autoplay:false,loop:true}};insert(p)}
function applyCanvasPreset(value:string){
 if(!document.scene||busy.value)return
 const [width,height]=value.split('x').map(Number);if(![1920,3840,7680].includes(width)||![1080,2160].includes(height))return
 const scene=document.scene,scale=Math.min(width/scene.width,height/scene.height),dx=(width-scene.width*scale)/2,dy=(height-scene.height*scale)/2
 const panels=document.panels.map(p=>({...p,x:Math.round(p.x*scale+dx),y:Math.round(p.y*scale+dy),w:Math.max(20,Math.round(p.w*scale)),h:Math.max(20,Math.round(p.h*scale)),style:{showTitle:true,titleAlign:'left' as const,...p.style,...(p.style?.fontSize?{fontSize:Math.max(10,Math.min(96,Math.round(p.style.fontSize*scale)))}:{})},...(p.content?.container?{content:{...p.content,container:{...p.content.container,padding:Math.min(40,Math.round(p.content.container.padding*scale))}}}:{})}))
 try{validateContainerLayout(panels,document.kind);flush();document.panels=panels;document.scene={...scene,width,height};ElMessage.success('画布与组件已等比调整，可撤销')}catch(e){ElMessage.warning(e instanceof Error?e.message:'画布调整失败')}
}
function addModel(){const p=basePanel('scene3d');p.title='真实GLB模型';p.content={scene3d:{schemaVersion:1,mode:'model',cameraPreset:'orbit',rotateEnabled:true,zoomEnabled:true},model:{nodeField:'',valueField:'',normalColor:'#38BDF8',alertColor:'#F87171',autoRotate:false,playAnimation:false}};insert(p)}
function addClock(){const p=basePanel('clock');if(screen.value){p.w=Math.min(bounds.value.width,320);p.h=Math.min(bounds.value.height,96)}else{p.w=4;p.h=3}p.style={showTitle:false,titleAlign:'center'};p.content={text:'HH:mm:ss'};insert(p)}
function addIcon(item:IconPackItem){const p=basePanel('image');p.title=item.label;if(screen.value){p.w=Math.min(bounds.value.width,96);p.h=Math.min(bounds.value.height,96)}else{p.w=2;p.h=3}p.style={showTitle:false,titleAlign:'left'};p.content={image:iconPngDataUrl(item)};insert(p)}
function addBuiltin(m:BuiltinMaterial){applyMaterial(m.image,m.label,{w:m.w,h:m.h})}
function applyMaterial(image:string,name='',size?:{w:number;h:number}){if(busy.value)return;if(selected.value?.componentType==='image' && !selected.value.locked){void applyImage(selected.value.key,image);return}if(full.value){ElMessage.warning('组件数量已达上限');return}const panel=basePanel('image');panel.title=(name||'图片').slice(0,200);panel.style={showTitle:false,titleAlign:'left'};if(screen.value){panel.w=Math.min(bounds.value.width,size?.w || 420);panel.h=Math.min(bounds.value.height,size?.h || 280)}else if(size){panel.w=Math.min(12,Math.max(2,Math.round(size.w/80)));panel.h=Math.min(20,Math.max(2,Math.round(size.h/40)))}panel.content={image};const p=place(panel);if(!p){ElMessage.warning('画布空间不足，请调整组件大小');return}flush();document.panels.push(p);selectedKey.value=p.key;selectedKeys.value=[p.key];propertyTab.value='component';flush()}
function addScene3D(){const p=basePanel('scene3d');if(screen.value){p.w=Math.min(bounds.value.width,640);p.h=Math.min(bounds.value.height,420)}p.title='食堂建筑 3D 场景';p.content={scene3d:{schemaVersion:1,mode:'building',cameraPreset:'orbit',fallbackMode:'poster',rotateEnabled:true,zoomEnabled:true,enabled:true}};insert(p)}
function addStatic(type:'text'|'image'){const p=basePanel(type);p.content=type==='text'?{text:'在此输入说明文字'}:{image:''};insert(p)}
function chooseChart(type:'chart'|'kpi'|'scene3d',replace=false){addingType.value=type;replacing.value=replace;chartSearch.value='';chartDialog.value=true}
function insertChart(c:ChartSummary){if(replacing.value && selected.value){flush();selected.value.chartId=c.id;if(addingType.value!=='scene3d')selected.value.componentType=addingType.value;selected.value.chartConfig=undefined;if(selected.value.componentType!=='scene3d')selected.value.content=undefined;flush();refreshPanel(selected.value.key)}else{const p=basePanel(addingType.value==='scene3d'?'chart':addingType.value);p.chartId=c.id;p.title=addingType.value==='kpi'?c.name+' · 汇总':c.name;insert(p)}chartDialog.value=false}
function duplicate(){if(!chosen.value.length || busy.value || hasLocked.value)return;if(chosen.value.some(p=>p.parentKey && !selectedKeys.value.includes(p.parentKey))){ElMessage.warning('请复制整个容器，或先移出成员');return}if(document.panels.length+chosen.value.length>DASHBOARD_PANEL_LIMIT){ElMessage.warning('复制后组件不能超过100个');return}const staged=[...document.panels],copies:Panel[]=[],copyGroups=new Map<string,string>(),copyKeys=new Map(chosen.value.map(p=>[p.key,crypto.randomUUID()]));const copyDx=screen.value?Math.min(32,bounds.value.width-Math.max(...chosen.value.map(p=>p.x+p.w))):0,copyDy=screen.value?Math.min(32,bounds.value.height-Math.max(...chosen.value.map(p=>p.y+p.h))):0;for(const original of chosen.value){const copy=JSON.parse(JSON.stringify(original)) as Panel;copy.key=copyKeys.get(original.key)!;if(copy.parentKey)copy.parentKey=copyKeys.get(copy.parentKey);if(copy.groupKey){if(!copyGroups.has(copy.groupKey))copyGroups.set(copy.groupKey,crypto.randomUUID());copy.groupKey=copyGroups.get(copy.groupKey)}copy.title=copy.title.slice(0,195)+' 副本';copy.locked=false;let placed=false;if(screen.value){const p={...copy,x:copy.x+copyDx,y:copy.y+copyDy};if(validLayout([...staged,p],bounds.value)){staged.push(p);copies.push(p);placed=true}}else for(let y=0;y<=120-copy.h && !placed;y++)for(let x=0;x<=12-copy.w && !placed;x++){const p={...copy,x,y};if(validLayout([...staged,p],bounds.value)){staged.push(p);copies.push(p);placed=true}}if(!placed){ElMessage.warning('画布空间不足，未复制任何组件');return}}try{validateContainerLayout(staged,document.kind)}catch{ElMessage.warning('复制后的容器关系无效');return}try{validateDashboardBudget(staged)}catch(e){ElMessage.warning(e instanceof Error?e.message:'组件预算超限');return}flush();document.panels=staged;selectedKeys.value=copies.map(p=>p.key);selectedKey.value=copies.find(p=>p.componentType==='container')?.key || selectedKeys.value.at(-1) || '';flush();if(copies.some(p=>p.chartId))refreshAll();ElMessage.info('已复制所选组件；筛选与联动可另行绑定')}
async function removePanel(key:string){return removeKeys([key])}
async function removeKeys(keys:string[]){keys=expandedSelection(document.panels,keys);if(busy.value || document.panels.some(p=>keys.includes(p.key) && p.locked)){ElMessage.warning('请先解锁组件');return}const set=new Set(keys),interaction=document.interaction;const used=interaction && (interaction.controls.some(c=>c.targets.some(t=>set.has(t.panel))) || interaction.links.some(l=>set.has(l.sourcePanel) || l.targets.some(t=>set.has(t.panel))));if(used){try{await ElMessageBox.confirm('删除所选组件会同步清理相关筛选和联动，可通过撤销恢复。','删除已绑定组件',{type:'warning'})}catch{return}}flush();document.panels=document.panels.filter(p=>!set.has(p.key));if(interaction){interaction.controls=interaction.controls.map(c=>({...c,targets:c.targets.filter(t=>!set.has(t.panel))})).filter(c=>c.targets.length);interaction.links=interaction.links.filter(l=>!set.has(l.sourcePanel)).map(l=>({...l,targets:l.targets.filter(t=>!set.has(t.panel))})).filter(l=>l.targets.length)}for(const key of keys){delete payloads[key];delete panelErrors[key]}clearSelection();flush()}
function removeSelected(){if(chosen.value.length)removeKeys([...selectedKeys.value])}
function layer(step:number){if(!selected.value || selected.value.locked || busy.value)return;const index=document.panels.findIndex(p=>p.key===selectedKey.value),target=index+step;if(target<0 || target>=document.panels.length)return;layoutCommand(()=>{const next=[...document.panels];[next[index],next[target]]=[next[target],next[index]];return next})}
function changeGeometry(key:'x'|'y'|'w'|'h',value:number){containerFormVersion.value++;if(!selected.value || selected.value.locked || !Number.isInteger(value))return;const current=selected.value;if(current.componentType==='container' && (key==='x' || key==='y')){layoutCommand(()=>movePanels(document.panels,expandedSelection(document.panels,[current.key]),key==='x'?value-current.x:0,key==='y'?value-current.y:0,bounds.value));return}const p={...current,[key]:value},next=document.panels.map(v=>v.key===p.key?p:v);if(!validLayout(next,bounds.value)){ElMessage.warning('组件不能重叠或超出画布边界');return}layoutCommand(()=>next)}
function applyLayout(layout:{key:string;x:number;y:number;w:number;h:number}[]){if(busy.value)return;const next=document.panels.map(p=>p.locked?{...p}:{...p,...layout.find(l=>l.key===p.key)});if(validLayout(next,bounds.value)){try{validateContainerLayout(next,document.kind);document.panels=next}catch(e){ElMessage.warning(e instanceof Error?e.message:'容器边界无效')}}}

async function applyImage(key:string,image:string){const p=document.panels.find(p=>p.key===key);if(!p || p.componentType!=='image' || p.locked || busy.value)return;const content={image},test=JSON.parse(snapshot());test.panels.find((v:Panel)=>v.key===key).content=content;if(JSON.stringify(test).length>1048576){ElMessage.warning('看板文档超过 1MB，请减少图片大小');return}flush();p.content=content;flush()}
async function uploadImage(event:Event){const input=event.target as HTMLInputElement,file=input.files?.[0],key=selectedKey.value;input.value='';if(!file || !selected.value || busy.value)return;let dataUrl='';try{dataUrl=await readImageFileAsDataUrl(file)}catch(e){ElMessage.warning(e instanceof Error?e.message:'请选择 512KB 以内的 PNG/JPEG/WebP/GIF/SVG 图片');return}const p=document.panels.find(p=>p.key===key);if(!p || p.componentType!=='image')return;if(checkPermi(['bi:asset:add','bi:dashboard:edit','bi:dashboard:add'])){try{const r=(await uploadStagingAsset(dataUrl,file.name.slice(0,200))).data;trackStagingAsset(r.id);applyImage(key,r.image);return}catch{/* 回退为仅本地嵌入 */}}applyImage(key,dataUrl)}
function applyChartConfig(key:string,config:PanelChartConfig|undefined,payload:PanelResult){const p=document.panels.find(p=>p.key===key);if(!p || p.locked || busy.value)return;flush();p.chartConfig=config;flush();requests[key]=(requests[key]||0)+1;panelLoading[key]=false;delete panelErrors[key];payloads[key]=payload;if(document.interaction?.links.some(l=>l.sourcePanel===key && config && l.sourceField!==config.dimensions[0]?.field))ElMessage.warning('组件维度已变更，请在“筛选与联动”中更新来源字段后保存')}
async function refreshPanel(key:string){const p=document.panels.find(p=>p.key===key);if(!p?.chartId || p.hidden)return;const e=epoch,v=(requests[key]||0)+1;requests[key]=v;panelLoading[key]=true;delete panelErrors[key];delete payloads[key];try{const result=(await previewDashboard({schemaVersion:1,name:document.name || '组件预览',kind:document.kind,layout:document.layout,scene:document.scene,panels:[{...JSON.parse(JSON.stringify(p)),groupKey:undefined,parentKey:undefined}],interaction:{controls:[],links:[]}},{filters:{},links:{}},id.value,version.value)).data;if(e!==epoch || requests[key]!==v || !document.panels.some(p=>p.key===key && !p.hidden))return;payloads[key]=result.payloads[key]}catch(err){if(e===epoch && requests[key]===v)panelErrors[key]=err instanceof Error?err.message:'图表加载失败，请检查权限或数据源'}finally{if(e===epoch && requests[key]===v)panelLoading[key]=false}}
async function refreshAll(){const e=epoch,keys=document.panels.filter(p=>p.chartId && !p.hidden).map(p=>p.key);loading.value=true;try{await runPanelQueue(keys,key=>refreshPanel(key),()=>e===epoch)}finally{if(e===epoch)loading.value=false}}
async function togglePreview(){flush();++epoch;preview.value=!preview.value;for(const key of Object.keys(panelLoading))panelLoading[key]=false}
async function storeCover(boardId:number,boardVersion:number){try{await nextTick();const image=await captureResourceCover();if(image)await saveResourceCover('dashboard',boardId,boardVersion,image)}catch{/* 封面失败不影响看板保存或发布 */}}
async function save(){if(!document.name.trim()){ElMessage.warning('请填写看板名称');return false}flush();saving.value=true;error.value='';try{const copy=normalizeDashboard(JSON.parse(snapshot()));copy.name=copy.name.trim();const r=(await saveDashboard(copy,id.value,version.value)).data;if(!id.value)resourceActions.value=['edit','publish','consume'];id.value=r.id;version.value=r.version;Object.assign(document,copy);baseline.value=snapshot();savedAt.value=new Date().toLocaleTimeString('zh-CN',{hour12:false});await storeCover(r.id,r.version);if(!route.params.id)await router.replace('/bi-admin/dashboard-workspace/'+r.id+'/edit');await flushStagingAssets();ElMessage.success('草稿已保存');return true}catch{error.value='保存失败，请检查组件内容、字段权限或版本冲突后重试';return false}finally{saving.value=false}}
async function publish(){
  const unbound=document.panels.filter(p=>isUnbound(p) && !p.hidden)
  if(unbound.length){
    selectPanel(unbound[0].key)
    inspectorOpen.value=true
    propertyTab.value='component'
    ElMessage.warning(`还有 ${unbound.length} 个数据组件未绑定图表，请在右侧「数据」中绑定后再发布`)
    return
  }
  try{await ElMessageBox.confirm('将保存并发布当前看板，替换查看端的发布版本。','发布看板',{type:'warning'})}catch{return}if(dirty.value || !id.value){if(!await save())return}saving.value=true;try{const r=(await publishDashboard(id.value!,version.value!)).data;version.value=r.version;await storeCover(id.value!,r.version);ElMessage.success('发布成功，可返回列表查看已发布看板')}catch{error.value='发布失败，请检查未绑定图表、图片/文本是否完整及图表权限；若版本冲突请重新打开'}finally{saving.value=false}
}
function closeInteraction(done:()=>void){flush();done()}
async function discard(){if(!dirty.value)return true;try{await ElMessageBox.confirm('当前草稿尚未保存，是否放弃修改？','未保存的修改',{type:'warning'});return true}catch{return false}}
onBeforeRouteLeave(discard)
function beforeUnload(event:BeforeUnloadEvent){if(dirty.value){event.preventDefault();event.returnValue=''}}
function keyboard(event:KeyboardEvent){const target=event.target as HTMLElement;if(target.closest('input,textarea,select,[contenteditable="true"],.viewport-tools,.guide-list,.guide,.el-dialog,.el-drawer,.el-message-box,[role="dialog"]') || preview.value || busy.value)return;const mod=event.ctrlKey || event.metaKey,key=event.key.toLowerCase();if(selectedKeys.value.length>1 && !mod && ['arrowleft','arrowright','arrowup','arrowdown'].includes(key)){event.preventDefault();const step=event.shiftKey?5:1;moveSelected(key==='arrowleft'?-step:key==='arrowright'?step:0,key==='arrowup'?-step:key==='arrowdown'?step:0);return}if(mod && key==='a'){event.preventDefault();selectAll();return}if(key==='escape'){clearSelection();return}if(mod && key==='z'){event.preventDefault();event.shiftKey?redo():undo()}else if(mod && key==='y'){event.preventDefault();redo()}else if(mod && key==='d' && selected.value){event.preventDefault();duplicate()}else if((key==='delete' || key==='backspace') && selected.value){event.preventDefault();removeSelected()}}
onMounted(async()=>{media=window.matchMedia('(max-width: 980px)');syncNarrow();media.addEventListener('change',syncNarrow);window.addEventListener('keydown',keyboard);window.addEventListener('beforeunload',beforeUnload);try{const existing=route.params.id;if(!checkPermi([existing?'bi:dashboard:edit':'bi:dashboard:add']))throw new Error('没有看板设计权限');if(existing){const d=(await getDashboardDraft(Number(existing))).data;id.value=d.id;version.value=d.version;resourceActions.value=d.resourceActions || [];Object.assign(document,normalizeDashboard(d.definition))}else if(route.query.styleOnly==='1'){const raw=window.history.state?.biStyleDraft;if(typeof raw!=='string')throw Error('风格初始化信息缺失，请从模板中心重新创建');const styled=parseTemplateStyleDraft(raw);if(styled.kind!==(route.query.kind==='screen'?'screen':'dashboard'))throw Error('模板风格与画布类型不一致');Object.assign(document,normalizeDashboard(styled))}charts.value=checkPermi(['bi:chart:list'])?((await listCharts()).data || []).filter(c=>c.resourceActions.includes('query')):[];await nextTick();baseline.value=snapshot();history.reset(snapshot());historyTick.value++;initializing.value=false;await refreshAll();if(route.query.preview==='1')preview.value=true}catch(err){initializing.value=false;loadFailed.value=true;baseline.value=snapshot();error.value=err instanceof Error?err.message:'看板加载失败'}})
onBeforeUnmount(()=>{++epoch;if(timer)clearTimeout(timer);media?.removeEventListener('change',syncNarrow);window.removeEventListener('keydown',keyboard);window.removeEventListener('beforeunload',beforeUnload);void flushStagingAssets()})
</script>
<style scoped>
.designer{--el-color-primary:#3563e9;--el-color-primary-light-3:#7292f0;--el-color-primary-light-7:#c2d0f8;--el-color-primary-light-9:#edf2ff;--editor-border:#e6ebf3;--editor-muted:#667085;height:var(--bi-content-height,100dvh);display:flex;flex-direction:column;overflow:hidden;background:#f6f8fc;color:#182230;font-family:var(--bi-font,Inter,-apple-system,BlinkMacSystemFont,'Segoe UI','PingFang SC','Microsoft YaHei',sans-serif)}
.designer-header{height:64px;flex-shrink:0;padding:0 16px;display:flex;align-items:center;justify-content:space-between;gap:12px;background:#fff;border-bottom:1px solid var(--editor-border);z-index:30}.document-heading,.header-actions{display:flex;align-items:center;gap:10px;min-width:0}.document-heading{flex:1}.brand-mark{font-size:29px;color:#3563e9;flex-shrink:0}.document-name{width:min(260px,22vw)}.document-name :deep(.el-input__wrapper){box-shadow:none;background:transparent;padding:0 4px}.document-name :deep(.el-input__inner){font-size:18px;font-weight:650;color:#182230}.document-name :deep(.el-input__wrapper.is-focus){box-shadow:0 0 0 1px #a8bdf5 inset}.save-state{display:flex;align-items:center;gap:7px;font-size:12px;color:#667085;white-space:nowrap}.save-state>.el-icon{font-size:16px}.save-state.unsaved{color:#b7791f}.insert-strip{display:flex;align-items:center;justify-content:center;gap:2px;flex:0 1 auto;padding:4px;border:1px solid var(--editor-border);border-radius:10px;background:#f8fafc}.insert-strip>button,.insert-strip :deep(.el-dropdown>button){display:flex;flex-direction:column;align-items:center;justify-content:center;gap:2px;min-width:56px;height:48px;border:0;background:transparent;color:#53637f;border-radius:8px;cursor:pointer;font:inherit;font-size:11px;padding:4px 6px}.insert-strip>button .el-icon,.insert-strip :deep(.el-dropdown>button .el-icon){font-size:18px}.insert-strip>button:hover:not(:disabled),.insert-strip>button.active,.insert-strip :deep(.el-dropdown>button:hover:not(:disabled)){color:#3563e9;background:#edf2ff}.insert-strip>button:disabled{opacity:.4;cursor:not-allowed}.header-actions{gap:8px;flex-shrink:0}.header-actions .el-button{margin:0;height:38px;padding:0 15px}.header-actions>.el-button.is-text{width:32px;padding:0;color:#526079;font-size:18px}.header-actions .el-dropdown .el-button{padding:0 13px}
.workspace{position:relative;flex:1;min-height:0;display:grid;grid-template-columns:56px 280px minmax(0,1fr) 320px}.workspace.is-preview{display:block;overflow:auto}.workspace:not(.layers-open){grid-template-columns:56px minmax(0,1fr) 320px}.workspace.inspector-closed:not(.is-narrow).layers-open{grid-template-columns:56px 280px minmax(0,1fr)}.workspace.inspector-closed:not(.is-narrow):not(.layers-open){grid-template-columns:56px minmax(0,1fr)}.workspace.is-narrow{grid-template-columns:48px minmax(0,1fr)}.workspace.is-narrow.layers-open{grid-template-columns:48px minmax(0,1fr)}
.asset-rail{display:flex;flex-direction:column;align-items:center;gap:10px;padding:10px 4px;border-right:1px solid var(--editor-border);background:#fff;z-index:12;overflow-y:auto}.asset-rail button{display:grid;place-items:center;width:40px;height:40px;border:0;background:transparent;color:#53637f;border-radius:7px;font-size:20px;cursor:pointer}.asset-rail button:hover,.asset-rail button.active{color:#3563e9;background:#edf2ff}.asset-rail button:disabled{opacity:.4;cursor:not-allowed}.asset-rail button:last-child{margin-top:auto}
.left-dock{margin:0;padding:0;line-height:normal;font-family:inherit;min-width:0;min-height:0;display:flex;flex-direction:column;background:#fff;border-right:1px solid var(--editor-border);overflow:hidden}.left-dock-heading{display:flex;align-items:center;gap:8px;padding:12px 10px 8px;border-bottom:1px solid #f0f2f7}.left-dock-heading>strong{font-size:14px;font-weight:650;color:#182230;white-space:nowrap}.left-dock-heading .el-button{margin-left:auto;padding:4px;height:26px;color:#667085}.left-tabs{display:flex;gap:2px;min-width:0}.left-tabs>button{border:0;background:transparent;color:#667085;font:inherit;font-size:12px;font-weight:600;padding:5px 7px;border-radius:6px;cursor:pointer}.left-tabs>button.active{background:#edf2ff;color:#3563e9}.library-scroll{overflow:auto;min-height:0;flex:1;padding:8px 10px 16px}.library-group{margin-top:12px}.library-group:first-child{margin-top:4px}.library-group h3{margin:0 0 8px;font-size:12px;color:#98a2b3;font-weight:650}.library-grid{display:grid;grid-template-columns:repeat(3,1fr);gap:8px}.library-grid.compact{grid-template-columns:repeat(2,1fr)}.library-grid>button{display:flex;flex-direction:column;align-items:center;justify-content:center;gap:6px;min-height:72px;border:1px solid #eef1f6;background:#fafbfd;color:#344563;border-radius:10px;padding:10px 6px;font:inherit;font-size:12px;cursor:pointer}.library-grid>button .el-icon{font-size:22px;color:#3563e9}.library-grid>button:hover:not(:disabled){border-color:#9cb7fa;background:#f6f8ff;color:#3563e9}.library-grid>button:disabled{opacity:.45;cursor:not-allowed}.library-grid.compact>button{min-height:58px;font-size:11px}.icon-pack{display:grid;grid-template-columns:repeat(4,1fr);gap:6px;margin-bottom:8px}.icon-chip{aspect-ratio:1;border:0;border-radius:8px;color:#fff;font-size:14px;font-weight:700;cursor:pointer;padding:0}.icon-chip:disabled{opacity:.45;cursor:not-allowed}.builtin-thumbs{display:grid;grid-template-columns:repeat(3,1fr);gap:6px;margin-bottom:8px}.builtin-thumb{display:flex;flex-direction:column;gap:4px;border:1px solid #eef1f6;background:#0f172a;border-radius:8px;padding:6px;cursor:pointer;font:inherit;color:#e2e8f0}.builtin-thumb img{width:100%;height:44px;object-fit:contain}.builtin-thumb span{font-size:10px;text-align:center;overflow:hidden;text-overflow:ellipsis;white-space:nowrap}.builtin-thumb:hover:not(:disabled){border-color:#38bdf8}.builtin-thumb:disabled{opacity:.45;cursor:not-allowed}.layer-toolbar{display:flex;align-items:center;justify-content:flex-end;gap:2px;padding:6px 8px;border-bottom:1px solid #f0f2f7}.layer-toolbar .el-button{font-size:11px;padding:3px 7px;height:24px;margin:0}.layer-area{display:flex;flex-direction:column;min-height:0;flex:1;overflow:hidden}.layer-area-head{display:flex;align-items:center;justify-content:space-between;margin:8px 8px 4px;padding:8px 10px;border-radius:8px;background:#edf2ff;color:#3563e9;font-size:13px;font-weight:650}.layer-area-head em{font-style:normal;font-size:12px;font-weight:600;color:#667085}.layer-list{overflow:auto;min-height:0;flex:1;padding:4px 6px 12px}.layer-row{display:flex;align-items:center;gap:2px;border-radius:6px;color:#5e6e88;min-height:34px;padding:0 4px;margin-bottom:1px}.layer-row.active{background:#edf2ff;color:#3563e9}.layer-row.nested{padding-left:14px}.layer-spacer{width:16px;flex-shrink:0}.layer-collapse,.layer-action{display:grid;place-items:center;width:22px;height:26px;padding:0;border:0;background:transparent;color:inherit;cursor:pointer;flex-shrink:0;opacity:.7}.layer-action:hover:not(:disabled),.layer-collapse:hover{opacity:1;color:#3563e9}.layer-action:disabled{opacity:.35;cursor:not-allowed}.layer-type{font-size:14px;width:16px;flex-shrink:0}.layer-item{display:flex;align-items:center;gap:6px;flex:1;min-width:0;padding:6px 2px;border:0;background:transparent;color:inherit;text-align:left;cursor:pointer;font:inherit;font-size:13px}.layer-item>span{white-space:nowrap;overflow:hidden;text-overflow:ellipsis;flex:1;min-width:0}.layer-unbound{flex-shrink:0;font-style:normal;font-size:10px;color:#b7791f;background:#fff7e6;border-radius:4px;padding:1px 4px}.rail-empty{font-size:12px;color:#98a2b3;padding:14px;line-height:1.8}.unbound-hint{font-style:normal;color:#b7791f}
.stage{position:relative;z-index:0;min-width:0;min-height:0;overflow:auto;background:#f6f8fc;padding:24px 18px 64px}.is-preview .stage{padding:24px;overflow:auto;min-height:100%}.canvas-area{height:100%;min-height:0;position:relative}.selection-toolbar{position:absolute;right:20px;top:16px;z-index:14;display:flex;align-items:center;gap:2px;padding:3px 7px;background:#fff;border:1px solid var(--editor-border);border-radius:6px;box-shadow:0 3px 10px #132a5108}.selection-toolbar>span{max-width:140px;overflow:hidden;text-overflow:ellipsis;white-space:nowrap;font-size:11px;color:#667085;margin-right:6px}.selection-toolbar .el-button{padding:5px;height:26px;margin:0;color:#53637f}
.canvas-empty{height:100%;min-height:220px;display:flex;align-items:center;justify-content:center;flex-direction:column;text-align:center;padding:24px}.empty-icon{font-size:42px;color:#9bb6f5}.canvas-empty h2{font-size:21px;margin:20px 0 8px}.canvas-empty p{font-size:13px;color:#667085;max-width:340px;line-height:1.8;margin:0 0 20px}.canvas-area :deep(.canvas-scroll){padding:12px;border:1px solid var(--editor-border);border-radius:8px;min-height:100%}
.inspector{margin:0;padding:0;line-height:normal;font-family:inherit;min-width:0;min-height:0;background:#fff;overflow-y:auto;border-left:1px solid var(--editor-border);border-radius:0}.inspector-context{display:flex;gap:9px;align-items:center;padding:24px 18px 17px;min-height:72px}.inspector-context>.el-select{width:78px;flex-shrink:0}.inspector-context :deep(.el-select__wrapper){box-shadow:none;padding:0;min-height:32px}.inspector-context>span{display:flex;align-items:center;gap:8px;flex:1;overflow:hidden;white-space:nowrap;text-overflow:ellipsis;font-size:13px;font-weight:600;min-width:0}.inspector-context>span>.el-icon{color:#3563e9;font-size:17px;flex-shrink:0}.property-form{padding:12px 20px 24px}.selected-property-form{padding:0}.property-form :deep(.el-form-item__label){font-size:12px;color:#667085}.property-form :deep(.el-input__wrapper),.property-form :deep(.el-select__wrapper){min-height:34px;font-size:13px}.property-help{font-size:12px;color:#8993a5;line-height:1.8}.property-section{font-size:13px;font-weight:600;margin:22px 0 12px;color:#344563}.property-actions{display:flex;flex-wrap:wrap;gap:6px}.property-actions .el-button{margin:0}.inspector-empty{padding:85px 24px;display:flex;flex-direction:column;align-items:center;text-align:center;gap:16px;color:#98a2b3;font-size:12px}.inspector-empty>.el-icon{font-size:32px;color:#bac8df}.inspector-empty strong{color:#667085;font-weight:500}.inspector-empty p{margin:0}.alignment-buttons{display:grid;grid-template-columns:1fr 1fr;gap:8px;margin:18px 0}.alignment-buttons .el-button{margin:0}.image-thumbnail{width:100%;max-height:140px;object-fit:contain;margin:12px 0;background:#f6f8fc}.upload-button{display:flex;align-items:center;justify-content:center;gap:8px;border:1px dashed #bdccef;border-radius:6px;padding:12px;color:#3563e9;font-size:12px;cursor:pointer}.upload-button input{position:absolute;width:1px;height:1px;opacity:0}.designer-status{display:flex;justify-content:space-between;gap:16px;padding:7px 18px;background:#fff;border-top:1px solid var(--editor-border);font-size:10px;color:#98a2b3;flex-shrink:0}.chart-choices{max-height:55vh;overflow:auto;padding-top:14px}.chart-choices>button{display:flex;align-items:center;gap:14px;width:100%;padding:14px;margin-bottom:8px;background:#fff;border:1px solid var(--editor-border);border-radius:8px;text-align:left;cursor:pointer}.chart-choices>button:hover{border-color:#9cb7fa;background:#f6f8ff}.choice-symbol{font-size:26px;color:#3563e9}.chart-choices>button>span{display:flex;flex-direction:column;gap:5px;flex:1}.chart-choices strong{font-size:13px;color:#344563}.chart-choices small{font-size:11px;color:#8993a5}
.asset-rail button:focus-visible,.layer-item:focus-visible,.layer-collapse:focus-visible{outline:2px solid #3563e9;outline-offset:-2px}
@media(max-width:1200px){.workspace.layers-open{grid-template-columns:48px 240px minmax(0,1fr) 290px}.workspace:not(.layers-open){grid-template-columns:48px minmax(0,1fr) 290px}.asset-rail button{width:36px;height:36px}.insert-strip>button,.insert-strip :deep(.el-dropdown>button){min-width:48px;height:44px;font-size:10px}.document-name{width:180px}.save-state{display:none}.header-actions .el-button{padding:0 11px}}
@media(max-width:980px){.designer-header{padding:0 12px;gap:8px;flex-wrap:wrap;height:auto;min-height:64px;padding-top:8px;padding-bottom:8px}.document-name{width:180px}.document-name :deep(.el-input__inner){font-size:15px}.insert-strip{order:3;width:100%;justify-content:flex-start;overflow:auto}.header-actions{gap:5px;margin-left:auto}.header-actions .el-button{padding:0 10px;height:34px}.inspector-shell{max-height:var(--bi-content-height,100dvh);overflow:auto;padding-bottom:24px}.left-dock{position:absolute;z-index:18;left:48px;top:0;bottom:0;width:min(280px,78vw);border-right:1px solid var(--editor-border);box-shadow:8px 0 24px #142b5112}.workspace.is-narrow.layers-open{grid-template-columns:48px minmax(0,1fr)}.selection-toolbar>span{max-width:100px}}
@media(max-width:700px){.designer-header{min-height:92px;padding:8px 10px;gap:4px}.document-heading{width:100%;flex:auto}.document-name{width:auto;flex:1}.brand-mark{font-size:23px}.header-actions .el-button{height:29px;font-size:12px;padding:0 9px}.header-actions>.el-button.is-text{width:25px}.workspace.is-narrow{grid-template-columns:45px minmax(0,1fr)}.asset-rail{padding:8px 3px;gap:10px}.asset-rail button{width:34px;height:34px;font-size:18px}.stage{padding:16px 9px 60px}.left-dock{left:45px;width:min(260px,calc(100vw - 52px))}.selection-toolbar{right:9px;top:12px}.selection-toolbar>span{max-width:90px}.designer-status{padding:6px 10px;font-size:9px}.designer-status>span:last-child{max-width:55%;overflow:hidden;text-overflow:ellipsis;white-space:nowrap}}

/* Silver precision workbench: preserve the existing editor's functional surface. */
@media(min-width:1201px){
 .designer-header{height:64px;padding:0 14px;gap:12px}
 .document-name{width:min(260px,19vw)}
 .document-name :deep(.el-input__inner){font-size:18px}
 .insert-strip{padding:2px;border-radius:7px}
 .insert-strip>button,.insert-strip :deep(.el-dropdown>button){height:48px;min-width:56px;border-radius:5px}
 .header-actions{gap:6px}.header-actions .el-button{height:38px;padding:0 12px}
 .workspace{grid-template-columns:44px 248px minmax(0,1fr) 304px}
 .workspace:not(.layers-open){grid-template-columns:44px minmax(0,1fr) 304px}
 .workspace.inspector-closed:not(.is-narrow).layers-open{grid-template-columns:44px 248px minmax(0,1fr)}
 .workspace.inspector-closed:not(.is-narrow):not(.layers-open){grid-template-columns:44px minmax(0,1fr)}
 .asset-rail{padding:8px 3px;gap:8px}.asset-rail button{width:34px;height:34px;font-size:18px}
 .left-dock-heading{padding:10px 7px}.left-dock-heading>strong{display:none}
 .left-tabs>button{padding:6px 8px;font-size:13px}
 .layer-row{min-height:34px;margin-bottom:0}.layer-item{padding:4px 0;font-size:13px}
 .layer-area-head{margin:6px;padding:7px 9px}.layer-list{padding:2px 5px 12px}
 .stage{padding:12px 12px 54px}
 .inspector-context{padding:12px 14px;min-height:52px}
 .property-form{padding:10px 14px 20px}
 .inspector-empty{padding:36px 18px;gap:12px}
}
@media(min-width:1500px){.designer-header{position:relative}.insert-strip{position:absolute;left:50%;transform:translateX(-50%)}.insert-strip>button,.insert-strip :deep(.el-dropdown>button){min-width:64px}}
@media(max-width:1200px){.workspace.is-narrow,.workspace.is-narrow:not(.layers-open){grid-template-columns:48px minmax(0,1fr)}}
@media(max-width:700px){.workspace.is-narrow,.workspace.is-narrow:not(.layers-open){grid-template-columns:45px minmax(0,1fr)}}
</style>
