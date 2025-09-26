import { defineStore } from 'pinia';
import { ref, computed } from 'vue';
import { useRouter } from 'vue-router';
import { reissue } from '@/api/auth/authApi.js';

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
    const accessToken = ref(null);
    const refreshToken = ref(null);
    const nickname = ref(null);
    const router = useRouter();

    const isLoggedIn = computed(() => !!accessToken.value);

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
        console.log("Auth: logging out.");
        localStorage.removeItem('accessToken');
        localStorage.removeItem('refreshToken');
        accessToken.value = null;
        refreshToken.value = null;
        nickname.value = null;
        if (router) {
            router.push('/');
        }
    }

    function setAccessToken(newAccessToken) {
        localStorage.setItem('accessToken', newAccessToken);
        accessToken.value = newAccessToken;
        const decoded = decodeJwt(newAccessToken);
        if (decoded) {
            nickname.value = decoded.nickname;
        }
    }

    async function initializeAuth() {
        console.log("Auth: Initializing...");
        const storedAccessToken = localStorage.getItem('accessToken');
        const storedRefreshToken = localStorage.getItem('refreshToken');

        if (storedAccessToken) {
            const decoded = decodeJwt(storedAccessToken);
            if (!decoded) {
                logout();
                return;
            }

            // Check if token is expired (exp is in seconds, Date.now() is in ms)
            const isExpired = decoded.exp * 1000 < Date.now();

            if (isExpired) {
                if (storedRefreshToken) {
                    try {
                        console.log("Auth: Access token expired, attempting to refresh...");
                        const { data } = await reissue(storedRefreshToken);
                        login(data.accessToken, data.refreshToken); // Use existing login function
                        console.log("Auth: Token refreshed successfully.");
                    } catch (error) {
                        console.error("Auth: Failed to refresh token, logging out.", error);
                        logout();
                    }
                } else {
                    console.log("Auth: Access token expired, no refresh token available. Logging out.");
                    logout();
                }
            } else {
                // Token is valid, initialize store state
                console.log("Auth: Token is valid.");
                accessToken.value = storedAccessToken;
                refreshToken.value = storedRefreshToken;
                nickname.value = decoded.nickname;
            }
        } else {
            console.log("Auth: No access token found in local storage.");
        }
    }

    // Initialize authentication logic when the store is created
    initializeAuth();

    return { accessToken, refreshToken, nickname, isLoggedIn, login, logout, setAccessToken, initializeAuth };
});
