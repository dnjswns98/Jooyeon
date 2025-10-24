upstream backend_active {
  server backend_green:8080 max_fails=3 fail_timeout=5s;
  keepalive 32;
}
