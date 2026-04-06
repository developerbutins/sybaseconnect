$ScriptDir = Split-Path -Parent $MyInvocation.MyCommand.Path
$RootDir = Resolve-Path (Join-Path $ScriptDir "..")
$ConfigFile = if ($env:SYBASECONNECT_CONFIG) { $env:SYBASECONNECT_CONFIG } else { Join-Path $RootDir "conf\app.properties" }
$SecretsFile = if ($env:SYBASECONNECT_SECRETS) { $env:SYBASECONNECT_SECRETS } else { Join-Path $RootDir "conf\secrets.properties" }
$AppJar = if ($env:SYBASECONNECT_APP_JAR) { $env:SYBASECONNECT_APP_JAR } else { Join-Path $RootDir "dist\lib\sybaseconnect-app.jar" }
$JavaBin = if ($env:JAVA_HOME -and (Test-Path (Join-Path $env:JAVA_HOME "bin\java.exe"))) { Join-Path $env:JAVA_HOME "bin\java.exe" } else { "java" }
& $JavaBin -cp $AppJar com.sybaseconnect.mcp.McpServerMain --config $ConfigFile --secrets $SecretsFile
