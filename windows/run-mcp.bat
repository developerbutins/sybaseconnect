@echo off
setlocal
set SCRIPT_DIR=%~dp0
set ROOT_DIR=%SCRIPT_DIR%..
set CONFIG_FILE=%ROOT_DIR%\conf\app.properties
set SECRETS_FILE=%ROOT_DIR%\conf\secrets.properties
set APP_JAR=%ROOT_DIR%\dist\lib\sybaseconnect-app.jar

if not "%SYBASECONNECT_CONFIG%"=="" set CONFIG_FILE=%SYBASECONNECT_CONFIG%
if not "%SYBASECONNECT_SECRETS%"=="" set SECRETS_FILE=%SYBASECONNECT_SECRETS%
if not "%SYBASECONNECT_APP_JAR%"=="" set APP_JAR=%SYBASECONNECT_APP_JAR%

set JAVA_BIN=java
if not "%JAVA_HOME%"=="" if exist "%JAVA_HOME%\bin\java.exe" set JAVA_BIN=%JAVA_HOME%\bin\java.exe

"%JAVA_BIN%" -cp "%APP_JAR%" com.sybaseconnect.mcp.McpServerMain --config "%CONFIG_FILE%" --secrets "%SECRETS_FILE%"
