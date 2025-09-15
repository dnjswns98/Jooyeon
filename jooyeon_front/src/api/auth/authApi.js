import http from '../axios';

export const login = (email, password) => {
  return http.post('/api/v1/auth/login', { email, password });
};

export const regist = (email, nickname, password) => {
  return http.post('/api/v1/user/regist', { email, nickname, password });
};

export const reissue = (refreshToken) => {
    return http.post('/api/v1/auth/reissue', { refreshToken });
}
