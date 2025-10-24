FROM jooyeon-frontend:artifact AS artifact
FROM nginx:alpine

COPY nginx.conf /etc/nginx/conf.d/default.conf
COPY --from=artifact /static /usr/share/nginx/html

EXPOSE 80 443
CMD ["nginx","-g","daemon off;"]
