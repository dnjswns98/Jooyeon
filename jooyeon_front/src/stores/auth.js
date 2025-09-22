import { defineStore } from 'pinia';
import { ref, computed } from 'vue';
import { useRouter } from 'vue-router';

// Base64-url decoding function
function b64DecodeUnicode(str) {
    return decodeURIComponent(atob(str.replace(/-/g, '+').replace(/_/g, '/')).split('').map(function(c) {
        return '%' + ('00' + c.charCodeAt(0).toString(16)).slice(-2);
    }).join(''));
}

function decodeJwt(token) {
    try {
        const base64Url = token.split('.')[1];
        const base64 = base64Url.replace(/-/g, '+').replace(/_/g, '/');
        const jsonPayload = decodeURIComponent(atob(base64).split('').map(function(c) {
            return '%' + ('00' + c.charCodeAt(0).toString(16)).slice(-2);
        }).join(''));

        return JSON.parse(jsonPayload);
    } catch (e) {
        console.error("Failed to decode JWT", e);
        return null;
    }
}

export const useAuthStore = defineStore('auth', () => {
    const accessToken = ref(localStorage.getItem('accessToken') || null);
    const refreshToken = ref(localStorage.getItem('refreshToken') || null);
    const nickname = ref(null);

    const isLoggedIn = computed(() => !!accessToken.value);

    if (accessToken.value) {
        const decoded = decodeJwt(accessToken.value);
        if (decoded) {
            nickname.value = decoded.nickname;
        }
    }

    const router = useRouter();

    function login(newAccessToken, newRefreshToken) {
        localStorage.setItem('accessToken', newAccessToken);
        localStorage.setItem('refreshToken', newRefreshToken);
        accessToken.value = newAccessToken;
        refreshToken.value = newRefreshToken;

        const decoded = decodeJwt(newAccessToken);
        if (decoded) {
            nickname.value = decoded.nickname;
        }
    }

    function logout() {
        localStorage.removeItem('accessToken');
        localStorage.removeItem('refreshToken');
        accessToken.value = null;
        refreshToken.value = null;
        nickname.value = null;
        router.push('/login');
    }

    function setAccessToken(newAccessToken) {
        localStorage.setItem('accessToken', newAccessToken);
        accessToken.value = newAccessToken;
    }

    return { accessToken, refreshToken, nickname, isLoggedIn, login, logout, setAccessToken };
});
