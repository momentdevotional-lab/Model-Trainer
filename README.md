# Model Trainer (Android) v4.0

Complete, login-free Jetpack Compose Android app engineered for **AI model training on Google Colab**.

## What's Included
- **Trainer Tab**: Dual-model engine (**Fast Parallel**, **A→B Verify**, **Single**) with 3 permanent pinned model slots (**Qwen 2.5 Coder 32B**, **DeepSeek R1**, **Llama 3.3 70B**) and Google Colab training presets.
- **Turbo Paste Shell**: Unlimited multi-line bash/Python paste box with auto-detection, live streaming output, Stop/Kill button, Colab cell copy (`%%python`/`%%bash`), and 1-tap error debugging.
- **Secure Browser**: Brave/Chrome-style hardened WebView with ad/tracker **Shields**, HTTP→HTTPS upgrade, strict TLS, third-party cookies blocked, data wipe button, and quick links.
- **Connectors Hub**: Connect & test **Google Drive** (auto-transfer + zero mobile storage), **Google Colab Tunnel**, **GitHub**, **Hugging Face Hub**, **Kaggle**, **Weights & Biases (W&B)**, and **Custom MCP / Webhook** endpoints.
- **Providers Tab (38 Built-In)**: NVIDIA NIM, Groq, Cloudflare Workers AI, OpenRouter, Google Gemini, OpenAI, Anthropic, DeepSeek, Qwen, Mistral, Cerebras, SambaNova, Hugging Face Router, Together, Fireworks, DeepInfra, SiliconFlow, Novita, Hyperbolic, Lepton, Nebius, Chutes, Cohere, Perplexity, AI21, and local/tunnel presets.
- **Fantasy Dragon App Icon**: Bundled crisp 512×512 PNG (`res/drawable-nodpi/ic_model_trainer_fantasy.png`).

## Build APK via GitHub Actions
1. Upload all files from this ZIP to a GitHub repository (keeping `.github/workflows/android-debug.yml`).
2. Open the **Actions** tab and run **Build Model Trainer APK**.
3. Download `Model-Trainer-debug-apk` (`app-debug.apk`).
