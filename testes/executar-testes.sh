#!/usr/bin/env bash
set -u
cd "$(dirname "$0")/.."

rm -rf build
mkdir -p build/original build/revisado build/teste-original

javac -encoding UTF-8 -d build/original original/EstoqueArquivo.java testes/original/ExecutorOriginal.java || exit 1
javac -encoding UTF-8 -d build/teste-original testes/original/TesteOriginal.java || exit 1
javac -encoding UTF-8 -d build/revisado revisado/*.java testes/revisado/TesteRevisado.java || exit 1

java -Dstdout.encoding=UTF-8 -Dcp.original="$(pwd)/build/original" -cp build/teste-original TesteOriginal
echo
java -Dstdout.encoding=UTF-8 -cp build/revisado TesteRevisado
