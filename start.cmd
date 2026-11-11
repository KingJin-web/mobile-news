@echo off
chcp 65001 >nul
title mobile-news
echo ==============================================
echo   掌上新闻 mobile-news  (Spring Boot + SQLite)
echo   启动后访问: http://localhost:8080
echo ==============================================
cd /d "%~dp0"
java -jar target\mobile-news-1.0.0.jar
pause
