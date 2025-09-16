import { defineStore } from 'pinia';
import { ref } from 'vue';

export const useToastStore = defineStore('toast', () => {
    const isVisible = ref(false);
    const message = ref('');
    const type = ref('success'); // 'success' or 'error'
    let timeoutId = null;

    function showToast(newMessage, newType = 'success', duration = 3000) {
        if (timeoutId) {
            clearTimeout(timeoutId);
        }

        message.value = newMessage;
        type.value = newType;
        isVisible.value = true;

        timeoutId = setTimeout(() => {
            isVisible.value = false;
        }, duration);
    }

    return { isVisible, message, type, showToast };
});
