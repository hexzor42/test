Caducei Landing
--------------
Откройте landing/index.html в браузере — это премиальный лендинг со скриншотами на русском.
Для деплоя на сервер:
  sudo mkdir -p /var/www/caducei/landing
  sudo cp -r landing/* /var/www/caducei/landing/
  # Nginx server { server_name caducei.ru; root /var/www/caducei/landing; }
