<script setup>
import { ref } from 'vue';
import { useLeafletMap } from '@/composables/useLeafletMap';
import { pinIcon } from '@/utils/mapIcons';

// 상세 오른쪽의 작은 지도 : 좌표 하나에 핀 하나
const props = defineProps({ lat: Number, lng: Number, type: [Number, String] });

const el = ref(null);
const map = useLeafletMap(el, { center: [props.lat, props.lng], zoom: 15 });
map.whenReady(() => map.addMarker([props.lat, props.lng], pinIcon(props.type)));
</script>

<template>
  <div class="map-frame" style="height:220px;margin-top:20px"><div ref="el" class="map"></div></div>
</template>
