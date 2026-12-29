#!/bin/bash
set -e

# Скрипт сборки Brawl206.jar для Nokia 206 (CLDC 1.1 / MIDP 2.0)
# Требуется: JDK (javac, jar) и stubs midpapi20.jar + cldcapi11.jar (из Oracle Java ME SDK или FreeJ2ME/WTK)

CP="${J2ME_LIB:-lib/cldcapi11.jar:lib/midpapi20.jar}"
PREVERIFY="${PREVERIFY:-preverify}"

rm -rf build classes_pre Brawl206.jar
mkdir -p build classes_pre

echo "1/4 Компиляция исходников под CLDC 1.1 / MIDP 2.0..."
javac -source 1.3 -target 1.3 -bootclasspath "$CP" -encoding UTF-8 -d build src/*.java

echo "2/4 Преверификация байткода..."
if command -v "$PREVERIFY" >/dev/null 2>&1; then
    "$PREVERIFY" -classpath "$CP" -d classes_pre build
    PACK_DIR="classes_pre"
else
    echo "ВНИМАНИЕ: preverify не найден, упаковка без преверификации (для J2ME Loader подойдёт; для Nokia 206 используйте preverify)."
    PACK_DIR="build"
fi

echo "3/4 Упаковка Brawl206.jar..."
jar cfm Brawl206.jar META-INF/MANIFEST.MF -C "$PACK_DIR" . -C res .

SIZE=$(wc -c < Brawl206.jar | tr -d ' ')
echo "4/4 Обновление размера в Brawl206.jad ($SIZE байт)..."
sed -i.bak "s/^MIDlet-Jar-Size: .*/MIDlet-Jar-Size: $SIZE/" Brawl206.jad && rm -f Brawl206.jad.bak

echo "ГОТОВО! Файл Brawl206.jar создан ($SIZE байт — лимит Nokia 206: 1800000 байт)."
