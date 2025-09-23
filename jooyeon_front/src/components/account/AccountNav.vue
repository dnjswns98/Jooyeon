<template>
  <aside class="acc-nav" role="navigation" aria-label="내 계좌 내비게이션">
    <h3 class="acc-nav__title">MY</h3>

    <nav class="acc-nav__menu" role="tablist" aria-orientation="vertical">
      <button
        type="button"
        class="acc-nav__item"
        :class="{ active: modelValue === 'asset' }"
        role="tab"
        :aria-selected="modelValue === 'asset'"
        @click="update('asset')"
      >
        자산
      </button>

      <button
        type="button"
        class="acc-nav__item"
        :class="{ active: modelValue === 'trades' }"
        role="tab"
        :aria-selected="modelValue === 'trades'"
        @click="update('trades')"
      >
        거래내역
      </button>

      <button
        type="button"
        class="acc-nav__item"
        :class="{ active: modelValue === 'orders' }"
        role="tab"
        :aria-selected="modelValue === 'orders'"
        @click="update('orders')"
      >
        주문내역
      </button>

      <button
        type="button"
        class="acc-nav__item"
        :class="{ active: modelValue === 'returns' }"
        role="tab"
        :aria-selected="modelValue === 'returns'"
        @click="update('returns')"
      >
        수익분석
      </button>

      <button
        type="button"
        class="acc-nav__item"
        :class="{ active: modelValue === 'settings' }"
        role="tab"
        :aria-selected="modelValue === 'settings'"
        @click="update('settings')"
      >
        설정
      </button>
    </nav>
  </aside>
</template>

<script setup>
const props = defineProps({
  modelValue: { type: String, default: "asset" }, // 'asset' | 'trades' | 'orders' | 'returns'
});
const emit = defineEmits(["update:modelValue"]);
const update = (val) => emit("update:modelValue", val);
</script>

<style scoped>
.acc-nav {
  position: sticky;
  top: calc(var(--header-h, 96px) + 24px);
  align-self: start;
  z-index: 2;

  width: 260px;
  min-width: 260px;
  background: #fff;
  border: 1px solid #d9e2ef;
  border-radius: 16px;
  box-shadow: 0 10px 28px rgba(17, 24, 39, 0.07);
  padding: 16px 14px;
}
.acc-nav__title {
  font-size: 12px;
  font-weight: 800;
  letter-spacing: 0.04em;
  color: #90a0b7;
  margin: 6px 4px 12px;
}
.acc-nav__menu {
  display: grid;
  gap: 6px;
}

.acc-nav__item {
  display: flex;
  align-items: center;
  gap: 10px;
  width: 100%;
  padding: 12px 12px;
  border-radius: 12px;
  background: transparent;
  border: 0;
  color: #2a2f3a;
  font-weight: 700;
  text-align: left;
  cursor: pointer;
  transition: background 0.15s ease, color 0.15s ease, transform 0.06s ease;
}
.acc-nav__item:hover {
  background: #f3f6fb;
}
.acc-nav__item:active {
  transform: translateY(1px);
}
.acc-nav__item.active {
  color: #1d4ed8;
  background: linear-gradient(180deg, #eef6ff 0%, #e9f2ff 100%);
  border: 1px solid #d9e8ff;
}

@media (max-width: 1100px) {
  .acc-nav {
    width: 220px;
    min-width: 220px;
  }
}
@media (max-width: 960px) {
  .acc-nav {
    display: none;
  }
}
</style>
