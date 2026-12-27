# Atualizar somente ffmax_profile.json

O perfil de versão fica em profiles/ffmax_profile.json.
Ao importar um JSON pelo APK, ele é validado e copiado para filesDir/ffmax_profile.json.
Todos os valores são repassados à biblioteca JNI sem recompilação.

Campos: package_name, version, abi, libil2cpp_sha256 e native_rvas.
Os native_rvas contêm actor_update, player_get_head, player_get_team,
camera_get e aim_rotation_set. 0x0 significa RVA NÃO MAPEADO.

Os identificadores da metadata 0x06xxxxxx são TOKENS e não RVAs executáveis.
Este projeto registra RVAs mas não instala hooks nem executa RVAs do jogo.
Não é possível garantir compatibilidade futura trocando só o JSON:
assinaturas, estrutura IL2CPP e lógica do jogo podem mudar.
