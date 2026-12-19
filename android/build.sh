#!/bin/bash
# Compile « Aux Fourneaux » et produit dans out/ :
#   - Aux-Fourneaux.aab : le fichier à envoyer sur le Play Store (signé avec la clé d'envoi)
#   - Aux-Fourneaux.apk : le même, en APK signé (essais seulement : Play Protect bloque les APK hors Play Store)
# Outils attendus dans $SDK : bt/aapt2, android-36.jar, dx-30.0.2.jar, signer.jar (uber-apk-signer 1.3.0),
#   bundletool.jar (1.17.2)
set -e
unset JAVA_TOOL_OPTIONS _JAVA_OPTIONS
SDK=${SDK:-/home/claude/sdk}
JAR=$SDK/android-36.jar
VC=24; VN=0.24
cd "$(dirname "$0")"
# Clé de signature : jamais dans le dépôt. Fichier et mot de passe fournis par l'environnement.
KS_FILE=${KS_FILE:-keystore.jks}
: "${KS_PASS:?KS_PASS manquant (mot de passe de la clé de signature)}"
rm -rf build out && mkdir -p build/res build/gen build/classes build/dex out
# Date de construction (affichée en bas des Paramètres, standard du projet)
mkdir -p build/gen/com/auxfourneaux/app
echo "package com.auxfourneaux.app; final class BuildInfo { static final long TIME = $(date +%s)000L; private BuildInfo() { } }" > build/gen/com/auxfourneaux/app/BuildInfo.java
$SDK/bt/aapt2 compile --dir res -o build/res/res.zip
LINK="-I $JAR --manifest AndroidManifest.xml --min-sdk-version 26 --target-sdk-version 36 --version-code $VC --version-name $VN"
$SDK/bt/aapt2 link -o build/base.apk $LINK --java build/gen build/res/res.zip
$SDK/bt/aapt2 link -o build/proto.apk $LINK --proto-format build/res/res.zip
javac -encoding UTF-8 -nowarn -Xlint:-options -source 8 -target 8 -bootclasspath $JAR -d build/classes $(find src build/gen -name '*.java')
java -cp $SDK/dx-30.0.2.jar com.android.dx.command.Main --dex --min-sdk-version=26 --output=build/dex/classes.dex build/classes
cp build/base.apk build/unsigned.apk
(cd build/dex && zip -q -j ../unsigned.apk classes.dex)
[ -f "$KS_FILE" ] || keytool -genkeypair -keystore "$KS_FILE" -storepass "$KS_PASS" -keypass "$KS_PASS" -alias recettes \
  -keyalg RSA -keysize 2048 -validity 20000 -dname "CN=Aux Fourneaux" >/dev/null 2>&1
java -jar $SDK/signer.jar -a build/unsigned.apk -o build/signed --ks "$KS_FILE" --ksAlias recettes \
  --ksPass "$KS_PASS" --ksKeyPass "$KS_PASS" --allowResign >/dev/null
mv build/signed/*.apk out/Aux-Fourneaux.apk

# --- Android App Bundle (Play Store), signé avec la même clé (clé d'envoi ; Google signe l'appli) ---
mkdir -p build/module && (cd build/module && unzip -q ../proto.apk && mkdir -p manifest dex && mv AndroidManifest.xml manifest/ && cp ../dex/classes.dex dex/)
(cd build/module && zip -q -r ../base.zip .)
java -jar $SDK/bundletool.jar build-bundle --modules=build/base.zip --output=build/unsigned.aab
cp build/unsigned.aab out/Aux-Fourneaux.aab
jarsigner -sigalg SHA256withRSA -digestalg SHA-256 -keystore "$KS_FILE" -storepass "$KS_PASS" -keypass "$KS_PASS" \
  out/Aux-Fourneaux.aab recettes >/dev/null
ls -la out
