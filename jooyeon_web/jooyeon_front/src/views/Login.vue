<template>
  <div class="login-container">
    <div class="login-box">
      <h1 class="title">로그인</h1>
      <form @submit.prevent="handleLogin">
        <div class="input-group">
          <label for="email">이메일</label>
          <input type="email" id="email" v-model="email" required>
        </div>
        <div class="input-group">
          <label for="password">비밀번호</label>
          <input type="password" id="password" v-model="password" required>
        </div>
        <button type="submit" class="login-button">로그인</button>
      </form>
      <p v-if="errorMessage" class="error-message">{{ errorMessage }}</p>
      <p class="regist-link">
        계정이 없으신가요? <router-link to="/regist">회원가입</router-link>
      </p>
    </div>
  </div>
</template>

<script setup>
import { ref } from 'vue';
import { useRouter, useRoute } from 'vue-router';
import { login as apiLogin } from '@/api/auth/authApi';
import { useAuthStore } from '@/stores/auth';

const email = ref('');
const password = ref('');
const errorMessage = ref('');
const route = useRoute();
const router = useRouter();
const authStore = useAuthStore();

const handleLogin = async () => {
  try {
    const response = await apiLogin(email.value, password.value);
    const { accessToken, refreshToken } = response.data;

    authStore.login(accessToken, refreshToken);

    // 리디렉션할 경로가 쿼리에 있으면 해당 경로로, 없으면 홈으로 이동
    router.push(route.query.redirect || '/');
  } catch (error) {
    console.error('Login failed:', error);
    errorMessage.value = '이메일 또는 비밀번호가 올바르지 않습니다.';
  }
};
</script>

<style scoped>
.login-container {
  display: flex;
  justify-content: center;
  align-items: center;
  height: 100vh;
  background-color: #f7f8fa;
}

.login-box {
  width: 400px;
  padding: 40px;
  background-color: white;
  border-radius: 12px;
  box-shadow: 0 10px 25px rgba(0, 0, 0, 0.1);
  text-align: center;
}

.title {
  font-size: 24px;
  font-weight: 700;
  margin-bottom: 30px;
}

.input-group {
  margin-bottom: 20px;
  text-align: left;
}

.input-group label {
  display: block;
  margin-bottom: 8px;
  font-size: 14px;
  font-weight: 500;
  color: #5e6165;
}

.input-group input {
  width: 100%;
  padding: 12px;
  border: 1px solid #e4e5e7;
  border-radius: 8px;
  font-size: 16px;
}

.login-button {
  width: 100%;
  padding: 14px;
  border: none;
  border-radius: 8px;
  background-color: #4a90e2;
  color: white;
  font-size: 16px;
  font-weight: 700;
  cursor: pointer;
  transition: background-color 0.2s;
}

.login-button:hover {
  background-color: #357abd;
}

.error-message {
  margin-top: 20px;
  color: #d64545;
  font-size: 14px;
}

.regist-link {
  margin-top: 20px;
  font-size: 14px;
}

.regist-link a {
  color: #4a90e2;
  text-decoration: none;
  font-weight: 500;
}
</style>
