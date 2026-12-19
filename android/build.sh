#!/bin/bash
# Compile « Aux Fourneaux » et produit out/Aux-Fourneaux.apk (signé, à installer directement).
# Outils attendus dans $SDK : bt/aapt2, android-34.jar, dx-30.0.2.jar, signer.jar (uber-apk-signer 1.3.0)
set -e
unset JAVA_TOOL_OPTIONS _JAVA_OPTIONS
SDK=${SDK:-/home/claude/sdk}
JAR=$SDK/android-34.jar
VC=21; VN=0.21
cd "$(dirname "$0")"
# Clé de signature : jamais dans le dépôt. Fichier et mot de passe fournis par l'environnement.
KS_FILE=${KS_FILE:-keystore.jks}
: "${KS_PASS:?KS_PASS manquant (mot de passe de la clé de signature)}"
rm -rf build out && mkdir -p build/res build/gen build/classes build/dex out
# Date de construction (affichée en bas des Paramètres, standard du projet)
mkdir -p build/gen/com/auxfourneaux/app
echo "package com.auxfourneaux.app; final class BuildInfo { static final long TIME = $(date +%s)000L; private BuildInfo() { } }" > build/gen/com/auxfourneaux/app/BuildInfo.java
$SDK/bt/aapt2 compile --dir res -o build/res/res.zip
$SDK/bt/aapt2 link -o build/base.apk -I $JAR --manifest AndroidManifest.xml --java build/gen \
  --min-sdk-version 26 --target-sdk-version 34 --version-code $VC --version-name $VN build/res/res.zip
javac -encoding UTF-8 -nowarn -Xlint:-options -source 8 -target 8 -bootclasspath $JAR -d build/classes $(find src build/gen -name '*.java')
java -cp $SDK/dx-30.0.2.jar com.android.dx.command.Main --dex --min-sdk-version=26 --output=build/dex/classes.dex build/classes
cp build/base.apk build/unsigned.apk
(cd build/dex && zip -q -j ../unsigned.apk classes.dex)
[ -f "$KS_FILE" ] || keytool -genkeypair -keystore "$KS_FILE" -storepass "$KS_PASS" -keypass "$KS_PASS" -alias recettes \
  -keyalg RSA -keysize 2048 -validity 20000 -dname "CN=Aux Fourneaux" >/dev/null 2>&1
java -jar $SDK/signer.jar -a build/unsigned.apk -o build/signed --ks "$KS_FILE" --ksAlias recettes \
  --ksPass "$KS_PASS" --ksKeyPass "$KS_PASS" --allowResign >/dev/null
mv build/signed/*.apk out/Aux-Fourneaux.apk
ls -la out
