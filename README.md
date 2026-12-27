# Antigravity Termux (Android)

Reconstrução aberta estilo **Antigravity** para Android construída sobre o código-fonte oficial do **Termux** (`termux-app`), com suporte a APIs externas (**Google AI Studio**, **Groq**, **Agnes AI** e **OpenRouter**), explorador de arquivos com bloqueio estrito de `Android` e `data`, terminal Linux real do Termux e janela flutuante (`SYSTEM_ALERT_WINDOW`).

## Downloads (APKs prontos)

- **ARM64 (recomendado para celulares modernos — 37 MB):**
  [`apks/antigravity-termux_apt-android-7-debug_arm64-v8a.apk`](https://github.com/midiaboxstudio588-crypto/antigravity-termux/raw/main/apks/antigravity-termux_apt-android-7-debug_arm64-v8a.apk)
- **ARMv7 32-bit (34 MB):**
  [`apks/antigravity-termux_apt-android-7-debug_armeabi-v7a.apk`](https://github.com/midiaboxstudio588-crypto/antigravity-termux/raw/main/apks/antigravity-termux_apt-android-7-debug_armeabi-v7a.apk)
- **x86_64 (emuladores/ChromeOS — 37 MB):**
  [`apks/antigravity-termux_apt-android-7-debug_x86_64.apk`](https://github.com/midiaboxstudio588-crypto/antigravity-termux/raw/main/apks/antigravity-termux_apt-android-7-debug_x86_64.apk)
- **Universal (120 MB — todas as arquiteturas):**
  Como o GitHub limita arquivos comuns em 100 MB (e o upload direto de assets na Release falhou via proxy neste ambiente), o APK universal está dividido em 2 partes idênticas byte a byte em `apks/universal/`:
  - [`part00` (65 MB)](https://github.com/midiaboxstudio588-crypto/antigravity-termux/raw/main/apks/universal/antigravity-termux_apt-android-7-debug_universal.apk.part00)
  - [`part01` (55 MB)](https://github.com/midiaboxstudio588-crypto/antigravity-termux/raw/main/apks/universal/antigravity-termux_apt-android-7-debug_universal.apk.part01)
  
  Para reconstruir o APK universal (Linux/macOS/Termux):
  ```bash
  cat antigravity-termux_apt-android-7-debug_universal.apk.part* > antigravity-termux_apt-android-7-debug_universal.apk
  ```
  No Windows (CMD):
  ```bat
  copy /b antigravity-termux_apt-android-7-debug_universal.apk.part00 + antigravity-termux_apt-android-7-debug_universal.apk.part01 antigravity-termux_apt-android-7-debug_universal.apk
  ```
  Você também pode clicar em **Actions → Publish Release APKs → Run workflow** no GitHub para gerar automaticamente uma **GitHub Release** com o `universal.apk` unido pronto para download direto!

Checksums SHA-256 em [`apks/SHA256SUMS.txt`](apks/SHA256SUMS.txt).

## Funcionalidades

- **Agente AI autônomo** (`source/antigravity/AgentEngine.java` + `AgentTools.java`) com loop multi-etapas e ferramentas: `list_dir`, `view_file`, `write_file`, `replace_file_content`, `delete_file`, `search_files`, `run_command` (bash real do Termux), `open_in_terminal`, `web_search`, `fetch_url`, `update_plan`, `save_artifact` e `get_device_info`.
- **APIs externas configuráveis:**
  - **Google AI Studio (Gemini):** `https://generativelanguage.googleapis.com/v1beta/openai`
  - **Groq:** `https://api.groq.com/openai/v1`
  - **Agnes AI:** `https://apihub.agnes-ai.com/v1`
  - **OpenRouter:** `https://openrouter.ai/api/v1`
- **Proteção de pastas (`StorageGuard.java`):** bloqueia estritamente acesso às pastas `Android` e `data` (incluindo `Android/data`, `Android/obb`, `Android/media` e `/data`) no explorador, nas ferramentas do agente e nos comandos shell.
- **Janela flutuante (`FloatingOverlayService.java`):** bolha arrastável sobre outros apps com chat AI e console shell rápido (`/sh ...`).
- **Central de Permissões (`PermissionHelper.java`):** botões de um toque para conceder `SYSTEM_ALERT_WINDOW`, `MANAGE_EXTERNAL_STORAGE`, notificações e exceção de bateria.
- **Terminal Termux completo**, Console Rápido, Editor de Arquivos e Visualizador de Artefatos (Markdown/HTML).

## Observações de instalação

- Mantém o package ID `com.termux` para compatibilidade nativa com o bootstrap Linux oficial do Termux. Se você já tiver o Termux instalado, desinstale-o antes de instalar este APK.
- Assinado com a chave de teste/debug padrão do repositório `termux-app`.
- Por política do Android, permissões especiais (`Exibir sobre outros apps` e `Acesso a todos os arquivos`) precisam ser confirmadas uma vez na aba **Ferramentas**.
