@echo off
chcp 65001 >nul
title mobile-news
echo ==============================================
echo   掌上新闻 mobile-news  (Spring Boot + SQLite)
echo   启动后访问: http://localhost:8080
echo ==============================================
cd /d "%~dp0"
rem 显式指定端口：系统环境变量 SERVER__PORT 会覆盖默认配置
java -jar target\mobile-news-1.0.0.jar --server.port=8080
pause
