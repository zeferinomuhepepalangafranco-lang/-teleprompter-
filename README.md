# Foco Android — pacote pronto para GitHub Actions

Este ZIP contém a estrutura do projeto diretamente na raiz: `app/`, `.github/`, `build.gradle`, `settings.gradle` e `gradle.properties`.

## Publicar pelo Android com Termux

1. Descarregue `FOCO_ANDROID_PRONTO_GITHUB.zip` para Transferências.
2. No Termux, execute:

```bash
pkg update -y && pkg install git unzip -y
termux-setup-storage
```

3. Clone o repositório existente e extraia o pacote diretamente na raiz:

```bash
git clone https://github.com/zeferinomuhepepalangafranco-lang/-teleprompter-.git ~/foco-repo
unzip -o ~/storage/downloads/FOCO_ANDROID_PRONTO_GITHUB.zip -d ~/foco-repo
cd ~/foco-repo
rm -f FOCO_ANDROID_PROJETO.zip
git add -A
git commit -m "Prepare Foco Android APK build"
git push origin main
```

Se o Git pedir credenciais, use o seu utilizador GitHub e um Personal Access Token como palavra-passe. Nunca partilhe o token.

## Compilar e descarregar

Depois do `git push`, abra o repositório no GitHub → Actions → `Build Foco APK`. O workflow também inicia automaticamente após o envio. Quando terminar com sucesso, descarregue o artefacto `Foco-Android-APK`, extraia `app-debug.apk` e instale-o no Android.

O workflow aceita automaticamente as licenças Android através de `android-actions/setup-android@v4` e instala Android Platform 35 e Build Tools 35.0.0.

**Este ZIP é o projeto-fonte, não o APK compilado.** A compilação ocorre no GitHub Actions.
