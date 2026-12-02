# CArchiveXP

Gerenciador de arquivos Android nativo (Kotlin + Jetpack Compose) focado em navegação rápida e em mover arquivos sem bloqueios de permissão do Android 11 ao 16+, inclusive em `Android/data` e `Android/obb` via [Shizuku](https://shizuku.rikka.app/).

## Recursos

- Navegação instantânea com cache, abas múltiplas e trilha de pastas (breadcrumbs)
- Gaveta lateral com atalhos (Downloads, Câmera, Imagens, Documentos, Android/data, Android/obb) e uso do armazenamento
- Copiar, recortar, renomear, excluir, nova pasta e propriedades, com seleção múltipla
- Nuvem e outros locais: servidores WebDAV (Nextcloud, ownCloud, pCloud, Koofr, NAS) e pastas liberadas por outros apps pelo seletor do Android (cartão SD, pendrive, OneDrive, Nextcloud…). Copiar e recortar funcionam entre o celular e esses locais
- Resolução de conflitos: substituir, pular ou manter ambos (`nome (1).ext`)
- Acesso a `Android/data` e `Android/obb` por um serviço privilegiado do Shizuku (UID shell), sem passar bytes por IPC
- Temas: seguir o sistema, claro, escuro e preto AMOLED, com 8 cores de destaque ou Material You
- Miniaturas de imagens e lista confortável ou compacta

## Requisitos

- Android 8.0+ (minSdk 26), alvo Android 15 (SDK 35)
- Para `Android/data` e `Android/obb`: app Shizuku instalado e em execução

## Compilar

```bash
./gradlew assembleDebug
```

O APK fica em `app/build/outputs/apk/debug/app-debug.apk`.

## Arquitetura

```
app/src/main/
├── aidl/com/local/carchivexp/      # IPrivilegedFileService + RemoteFileEntry
└── java/com/local/carchivexp/
    ├── data/shizuku/               # PrivilegedFileService (processo remoto) e ShizukuBridge
    ├── data/vfs/                   # FileOps, Local/Shizuku/Saf/WebDav FileSystem, VfsRouter, VfsPaths
    ├── data/locations/             # Locais adicionados e senha cifrada no Android Keystore
    ├── data/settings/              # Preferências e temas
    └── ui/                         # Compose: navegador, gaveta, configurações, tema
```

## Versões

| Versão | Mudanças |
|--------|----------|
| 1.2.0 | Nuvem e outros locais: WebDAV/Nextcloud e pastas de outros apps (seletor do Android); copiar e recortar entre celular e nuvem; abrir arquivos remotos |
| 1.1.1 | Botão "Mover" renomeado para "Recortar" (recortar e colar), com ícone de tesoura |
| 1.1.0 | Renomeado para CArchiveXP; novo visual com gaveta lateral, temas e cores de destaque, miniaturas, abrir arquivos com outros apps |
| 1.0.0 | Versão inicial (OmniFiles) |
