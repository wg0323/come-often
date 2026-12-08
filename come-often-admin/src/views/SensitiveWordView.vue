<template>
  <div class="page-card">
    <div class="title">内容安全</div>
    <div class="subtitle">
      命中 BLOCK 直接拒收，命中 REVIEW 转待审核，ALLOW 为白名单；保存或删除后自动发布
    </div>

    <div class="status">
      <span>生效版本 v{{ status.version }}</span>
      <span>DB 版本 v{{ status.dbVersion }}</span>
      <span>词条 {{ status.wordCount }} 条</span>
      <el-button link type="primary" @click="loadStatus">刷新状态</el-button>
    </div>

    <div class="toolbar">
      <el-input
        v-model="keyword"
        placeholder="搜索敏感词"
        clearable
        style="width: 220px"
        @keyup.enter="search"
        @clear="search"
      />
      <el-select v-model="actionFilter" placeholder="全部处置" clearable style="width: 150px" @change="search">
        <el-option v-for="item in actions" :key="item.value" :label="item.label" :value="item.value" />
      </el-select>
      <el-button type="primary" @click="search">查询</el-button>
      <el-button @click="reset">重置</el-button>
      <el-button type="primary" plain @click="openCreate">新增词条</el-button>
      <el-button type="warning" :loading="publishing" @click="publish">重新发布</el-button>
    </div>

    <el-table v-loading="loading" :data="rows" border empty-text="暂无词条">
      <el-table-column prop="word" label="敏感词" min-width="160" show-overflow-tooltip />
      <el-table-column label="处置" width="130">
        <template #default="{ row }">
          <el-tag :type="tagType(row.action)">{{ actionText(row.action) }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="remark" label="备注" min-width="180" show-overflow-tooltip />
      <el-table-column label="启用" width="90">
        <template #default="{ row }">
          <el-switch :model-value="row.isEnabled === 1" disabled />
        </template>
      </el-table-column>
      <el-table-column prop="updateTime" label="更新时间" width="180" />
      <el-table-column label="操作" width="140" fixed="right">
        <template #default="{ row }">
          <el-button link type="primary" @click="openEdit(row)">编辑</el-button>
          <el-button link type="danger" @click="remove(row)">删除</el-button>
        </template>
      </el-table-column>
    </el-table>

    <div class="pager">
      <el-pagination
        layout="prev, pager, next"
        :total="total"
        :current-page="current"
        :page-size="size"
        @current-change="changePage"
      />
    </div>

    <el-dialog v-model="dialogVisible" :title="form.id ? '编辑词条' : '新增词条'" width="460px">
      <el-form label-width="90px">
        <el-form-item label="敏感词">
          <el-input v-model="form.word" maxlength="64" placeholder="最多 64 字" />
        </el-form-item>
        <el-form-item label="处置动作">
          <el-select v-model="form.action" style="width: 100%">
            <el-option v-for="item in actions" :key="item.value" :label="item.label" :value="item.value" />
          </el-select>
        </el-form-item>
        <el-form-item label="备注">
          <el-input v-model="form.remark" maxlength="128" placeholder="来源或说明" />
        </el-form-item>
        <el-form-item label="启用">
          <el-switch v-model="form.isEnabled" :active-value="1" :inactive-value="0" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="submit">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue';
import { ElMessage, ElMessageBox } from 'element-plus';
import { sensitiveWordApi } from '@/api/sensitiveWord';
import type { SensitiveWordForm, SensitiveWordItem, SensitiveWordStatus } from '@/api/sensitiveWord';

const actions = [
  { value: 'BLOCK', label: 'BLOCK 拒收' },
  { value: 'REVIEW', label: 'REVIEW 转审' },
  { value: 'ALLOW', label: 'ALLOW 白名单' },
];

const rows = ref<SensitiveWordItem[]>([]);
const total = ref(0);
const current = ref(1);
const size = ref(10);
const keyword = ref('');
const actionFilter = ref('');
const loading = ref(false);
const publishing = ref(false);
const submitting = ref(false);
const dialogVisible = ref(false);
const status = reactive<SensitiveWordStatus>({ version: 0, dbVersion: 0, wordCount: 0, builtAt: null });

const emptyForm = (): SensitiveWordForm => ({ word: '', action: 'REVIEW', remark: '', isEnabled: 1 });
const form = reactive<SensitiveWordForm>(emptyForm());

const actionText = (action: string): string => actions.find((item) => item.value === action)?.label ?? action;
const tagType = (action: string): 'danger' | 'warning' | 'success' | 'info' => {
  if (action === 'BLOCK') return 'danger';
  if (action === 'REVIEW') return 'warning';
  if (action === 'ALLOW') return 'success';
  return 'info';
};

const load = async (): Promise<void> => {
  loading.value = true;
  try {
    const page = await sensitiveWordApi.page({
      current: current.value,
      size: size.value,
      keyword: keyword.value,
      action: actionFilter.value,
    });
    rows.value = page.records;
    total.value = page.total;
  } finally {
    loading.value = false;
  }
};

const loadStatus = async (): Promise<void> => {
  Object.assign(status, await sensitiveWordApi.status());
};

const search = (): void => {
  current.value = 1;
  void load();
};

const reset = (): void => {
  keyword.value = '';
  actionFilter.value = '';
  current.value = 1;
  void load();
};

const changePage = (page: number): void => {
  current.value = page;
  void load();
};

const openCreate = (): void => {
  Object.assign(form, emptyForm());
  dialogVisible.value = true;
};

const openEdit = (row: SensitiveWordItem): void => {
  Object.assign(form, {
    id: row.id,
    word: row.word,
    action: row.action,
    remark: row.remark,
    isEnabled: row.isEnabled,
  });
  dialogVisible.value = true;
};

const submit = async (): Promise<void> => {
  if (!form.word.trim()) {
    ElMessage.warning('敏感词不能为空');
    return;
  }
  submitting.value = true;
  try {
    await sensitiveWordApi.save({ ...form, word: form.word.trim(), remark: form.remark.trim() });
    ElMessage.success('已保存并自动发布');
    dialogVisible.value = false;
    await Promise.all([load(), loadStatus()]);
  } finally {
    submitting.value = false;
  }
};

const remove = async (row: SensitiveWordItem): Promise<void> => {
  await ElMessageBox.confirm(`确定删除「${row.word}」？删除后自动发布`, '删除词条', { type: 'warning' });
  await sensitiveWordApi.remove(row.id);
  ElMessage.success('已删除并自动发布');
  await Promise.all([load(), loadStatus()]);
};

const publish = async (): Promise<void> => {
  await ElMessageBox.confirm('发布后新词库立即对评价检查生效，确定继续？', '发布词库', { type: 'warning' });
  publishing.value = true;
  try {
    const version = await sensitiveWordApi.publish();
    ElMessage.success(`已发布，版本 v${version}`);
    await Promise.all([load(), loadStatus()]);
  } finally {
    publishing.value = false;
  }
};

onMounted(async () => {
  await Promise.all([load(), loadStatus()]);
});
</script>

<style scoped>
.page-card {
  background: var(--co-surface);
  border: 1px solid var(--co-border);
  border-radius: 8px;
  padding: 20px 24px;
}

.title {
  font-size: 18px;
  font-weight: 600;
}

.subtitle {
  margin-top: 6px;
  color: var(--co-text-muted);
  font-size: 13px;
}

.status {
  display: flex;
  gap: 18px;
  align-items: center;
  margin-top: 14px;
  color: var(--co-text-muted);
  font-size: 13px;
}

.toolbar {
  display: flex;
  gap: 10px;
  flex-wrap: wrap;
  margin: 16px 0;
}

.pager {
  display: flex;
  justify-content: flex-end;
  margin-top: 14px;
}
</style>
