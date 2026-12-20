# OpenRedirex Assistant para Android

Este projeto inclui um app Android nativo que conversa com um modelo servido pelo
Ollama. O app não executa o scanner Bash nem faz varreduras de rede.

## Conectar ao Ollama

- **Emulador Android:** use `http://10.0.2.2:11434` como endereço do Ollama.
- **Celular físico:** use o endereço da máquina que executa Ollama na rede local,
  por exemplo `http://192.168.1.10:11434`. O telefone e o computador precisam
  estar na mesma rede. Configure o Ollama para aceitar conexões da rede local e
  permita a porta 11434 no firewall.
- Informe o nome de um modelo instalado, como `gpt-oss:20b`.

O Ollama precisa estar ativo. O app usa a API local `/api/chat`; não inclui nem
hospeda o modelo no APK.

## Gerar o APK

O workflow **Build Android APK** compila o APK de depuração em cada push e pull
request e publica `app-debug.apk` como artefato da execução em GitHub Actions.

Para compilar localmente, instale JDK 17, Android SDK (API 35) e Gradle 8.9 e
execute:

```bash
gradle --no-daemon :app:assembleDebug
```

O APK será gerado em `app/build/outputs/apk/debug/app-debug.apk`. Para
distribuição pública, gere e assine um APK de release com uma chave própria.
