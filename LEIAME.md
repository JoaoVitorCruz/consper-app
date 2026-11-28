# Cancela — versão de teste (0.2)

Testa botão do fone, ditado com a tela bloqueada e resposta por voz.
Ainda **não faz consultas**.

## Como ditar
- Placa: dite direto.
- Cartão: "cartão" e os 6 dígitos.
- Ticket: "ticket" e os 8 dígitos finais (o 26000 é preenchido; falar o
  número inteiro também funciona).

## Gerar o APK (de preferência pelo computador)
1. Crie um repositório no GitHub.
2. Descompacte o zip e envie o conteúdo da pasta (Add file > Upload files).
   `settings.gradle` precisa ficar na raiz do repositório.
3. Confira se existe `.github/workflows/android.yml`. Pastas começadas com ponto
   costumam ficar ocultas; se faltar, use Add file > Create new file com esse
   caminho e cole o conteúdo do arquivo.
4. Aba Actions > Gerar APK > Run workflow (se ainda não rodou sozinho).
5. No fim, baixe `cancela-apk` em Artifacts, descompacte e instale o
   `app-debug.apk` no celular (permita instalar apps dessa origem).

Cada compilação usa uma chave de teste nova: desinstale a versão anterior
antes de instalar outra.

## Roteiro de teste
1. Conecte o fone, abra o app, toque em **Iniciar turno** e aceite as permissões.
2. Com a tela ligada, toque em **DITAR** e fale: "alfa bravo charlie um delta dois três".
3. Bloqueie o celular, aperte o botão do fone uma vez e dite de novo.
   Teste também "cartão" e "ticket".
4. Espere 10 minutos bloqueado e repita.
5. Repita com "Usar o microfone do fone Bluetooth" desmarcado.
6. Toque em **Copiar registro** e envie o texto na conversa.

Se outro app tocar música ou vídeo, ele pode tomar o botão do fone.
Se o app parar sozinho, coloque a bateria dele como "Sem restrições".
