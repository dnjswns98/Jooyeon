<template>
  <div class="regist-container">
    <div class="regist-box">
      <h1 class="title">회원가입</h1>
      <form @submit.prevent="handleRegist">
        <div class="input-group">
          <label for="email">이메일</label>
          <input type="email" id="email" v-model="email" required>
        </div>
        <div class="input-group">
          <label for="nickname">닉네임</label>
          <input type="text" id="nickname" v-model="nickname" required>
        </div>
        <div class="input-group">
          <label for="password">비밀번호</label>
          <input type="password" id="password" v-model="password" required>
        </div>
        <button type="submit" class="regist-button">회원가입</button>
      </form>
      <p v-if="errorMessage" class="error-message">{{ errorMessage }}</p>
      <p class="login-link">
        이미 계정이 있으신가요? <router-link to="/login">로그인</router-link>
      </p>
    </div>
  </div>
</template>

<script setup>
import { ref } from 'vue';
import { useRouter } from 'vue-router';
import { regist } from '@/api/auth/authApi';

const email = ref('');
const nickname = ref('');
const password = ref('');
const errorMessage = ref('');
const router = useRouter();

const handleRegist = async () => {
  try {
    await regist(email.value, nickname.value, password.value);
    router.push('/login');
  } catch (error) {
    console.error('Registration failed:', error);
    errorMessage.value = error.response?.data?.message || '회원가입에 실패했습니다. 입력 정보를 확인해주세요.';
  }
};
</script>

<style scoped>
.regist-container {
  display: flex;
  justify-content: center;
  align-items: center;
  height: 100vh;
  background-color: #f7f8fa;
}

.regist-box {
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

.regist-button {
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

.regist-button:hover {
  background-color: #357abd;
}

.error-message {
  margin-top: 20px;
  color: #d64545;
  font-size: 14px;
}

.login-link {
  margin-top: 20px;
  font-size: 14px;
}

.login-link a {
  color: #4a90e2;
  text-decoration: none;
  font-weight: 500;
}
</style>
