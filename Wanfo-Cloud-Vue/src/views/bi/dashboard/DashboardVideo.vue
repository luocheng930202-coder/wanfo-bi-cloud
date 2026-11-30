<template><div ref="host" class="dashboard-video"><p v-if="error" role="alert">{{error}}</p><p v-else-if="loading" role="status">正在加载视频…</p><p v-else-if="!media?.assetId">请在右侧上传视频素材</p><video v-else-if="url" ref="video" :src="url" :style="{objectFit:media.fit}" :loop="media.loop" muted playsinline controls preload="metadata" :autoplay="active&&media.autoplay&&!editing" @error="decodeError=true"/><p v-if="decodeError" role="alert">浏览器不支持此视频编码，请上传兼容的MP4/WebM。</p></div></template>
<script setup lang="ts">
import {computed,ref,watch,onMounted,onBeforeUnmount} from 'vue'
import type {MediaConfig} from '@/api/bi/dashboard'
import {useDashboardMedia,type MediaContext} from '@/utils/useDashboardMedia'
const props=defineProps<{media?:MediaConfig;context:MediaContext;editing?:boolean}>()
const host=ref<HTMLElement>(),inViewport=ref(true);let observer:IntersectionObserver|undefined
const video=ref<HTMLVideoElement>(),active=ref(!document.hidden),decodeError=ref(false)
const {url,error,loading}=useDashboardMedia(computed(()=>props.media?.assetId),computed(()=>props.context))
function visibility(){active.value=!document.hidden&&inViewport.value;if(!active.value)video.value?.pause();else if(props.media?.autoplay&&!props.editing)void video.value?.play().catch(()=>{})}
watch(()=>[url.value,props.editing,props.media?.autoplay],()=>{decodeError.value=false;visibility()},{flush:'post'})
onMounted(()=>{document.addEventListener('visibilitychange',visibility);if(host.value){observer=new IntersectionObserver(entries=>{inViewport.value=entries[0]?.isIntersecting??false;visibility()});observer.observe(host.value)}});onBeforeUnmount(()=>{observer?.disconnect();video.value?.pause();document.removeEventListener('visibilitychange',visibility)})
</script>
<style scoped>.dashboard-video{width:100%;height:100%;display:flex;align-items:center;justify-content:center;position:relative}.dashboard-video video{width:100%;height:100%;min-height:0}.dashboard-video p{font-size:13px;text-align:center;padding:12px;color:var(--bi-component-text,var(--bi-text))}</style>
