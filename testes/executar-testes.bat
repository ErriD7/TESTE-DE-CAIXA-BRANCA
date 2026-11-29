@echo off

chcp 65001 > nul
cd /d "%~dp0.."
if exist build rmdir /s /q build
mkdir build\original build\revisado build\teste-original
javac -encoding UTF-8 -d build\original original\EstoqueArquivo.java testes\original\ExecutorOriginal.java || exit /b 1
javac -encoding UTF-8 -d build\teste-original testes\original\TesteOriginal.java || exit /b 1
javac -encoding UTF-8 -d build\revisado revisado\EstoqueArquivo.java revisado\EstoqueException.java testes\revisado\TesteRevisado.java || exit /b 1
java -Dstdout.encoding=UTF-8 -Dcp.original="%cd%\build\original" -cp build\teste-original TesteOriginal
echo.
java -Dstdout.encoding=UTF-8 -cp build\revisado TesteRevisado
