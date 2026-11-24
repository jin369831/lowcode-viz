<script setup lang="ts">
import { computed } from 'vue'
import { MAX_PREVIEW_ROWS, buildTableColumns, readBoolean, readString } from '@/utils/designer'
import type { DatasetPreviewColumn, PageComponent } from '@/types/api'

/** 表格组件：按预览列渲染原生 table，支持斑马纹、表头开关与行数上限 */
const props = withDefaults(
  defineProps<{
    component: PageComponent
    rows?: Record<string, unknown>[]
    columns?: DatasetPreviewColumn[]
  }>(),
  { rows: undefined, columns: () => [] },
)

const tableLimit = computed(() =>
  Math.min(props.component.data?.limit ?? MAX_PREVIEW_ROWS, MAX_PREVIEW_ROWS),
)

const tableColumns = computed(() => buildTableColumns(props.columns ?? []))

const tableRows = computed(() => (props.rows ?? []).slice(0, tableLimit.value))

const showHeader = computed(() => readBoolean(props.component.props, 'showHeader', true))
const stripe = computed(() => readBoolean(props.component.props, 'stripe', true))
const titleText = computed(() => readString(props.component.props, 'title', ''))

function cellText(value: unknown): string {
  if (value === null || value === undefined || value === '') {
    return '-'
  }
  if (value instanceof Date) {
    return value.toISOString().slice(0, 10)
  }
  if (typeof value === 'object') {
    return JSON.stringify(value)
  }
  return String(value)
}
</script>

<template>
  <div class="renderer__table-wrap">
    <div v-if="titleText" class="renderer__title">{{ titleText }}</div>
    <table class="renderer__table">
      <thead v-if="showHeader">
        <tr>
          <th v-for="column in tableColumns" :key="column.prop">{{ column.label }}</th>
        </tr>
      </thead>
      <tbody>
        <tr
          v-for="(row, index) in tableRows"
          :key="index"
          :class="{ 'is-striped': stripe && index % 2 === 1 }"
        >
          <td v-for="column in tableColumns" :key="column.prop">
            {{ cellText(row[column.prop]) }}
          </td>
        </tr>
      </tbody>
    </table>
  </div>
</template>

<style scoped>
.renderer__table-wrap {
  width: 100%;
  height: 100%;
  overflow: auto;
  padding: 8px 10px;
  box-sizing: border-box;
}

.renderer__title {
  margin-bottom: 8px;
  color: #eaf2ff;
  font-size: 14px;
  font-weight: 500;
}

.renderer__table {
  width: 100%;
  border-collapse: collapse;
  color: #d6e2f5;
  font-size: 12px;
}

.renderer__table th,
.renderer__table td {
  padding: 6px 8px;
  border-bottom: 1px solid rgba(120, 150, 190, 0.22);
  text-align: left;
  white-space: nowrap;
}

.renderer__table th {
  color: #9fb4d4;
  font-weight: 500;
  background: rgba(59, 130, 246, 0.08);
}

.renderer__table tbody tr.is-striped {
  background: rgba(120, 150, 190, 0.08);
}
</style>
