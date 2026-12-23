# PhotoCleaner

App Android para **limpar a galeria do celular**: ele mostra uma foto ou vídeo por vez e você decide, arrastando o card ou tocando nos botões, se **mantém** (verde, direita) ou **manda para a lixeira** (vermelho, esquerda). O que foi para a lixeira do app pode ser restaurado ou excluído de vez, e o espaço liberado é contado para você.

<p align="center">
  <img src="docs/demo.gif" alt="Demonstração: arrastar para manter ou excluir, e desfazer" width="300">
</p>

*A demonstração usa as fotos de teste coloridas do build de debug, não fotos reais. [Versão em vídeo (MP4)](docs/demo.mp4).*

## O que o app faz

- **Revisão um a um:** arraste para a direita (manter) ou para a esquerda (excluir), ou use os botões. Soltar antes de 25% da largura da tela cancela o gesto.
- **Desfazer** a última decisão (botão azul), quantas vezes quiser dentro da sessão.
- **Retomar de onde parou:** cada decisão é gravada na hora (Room); o que você já revisou não volta a aparecer, mesmo depois de fechar o app.
- **Tela inicial que diz por onde começar:** um cartão com quantos itens faltam revisar e o botão **Revisar tudo**, sugestões de limpeza (*Fotos em sequência*, *Fotos semelhantes*, *Não são fotos*) e *Explorar* (Meses, Favoritas e, em *Explorar mais*, álbuns, categorias como *Câmera*, *WhatsApp*, *Instagram*, *Screenshots*, *Downloads* e *Vídeos*, itens mantidos, cofre e foto do dia).
- **Barra inferior** com Início, Galeria, Lixeira e Ajustes. A aba **Galeria** abre a grade de tudo, com filtros (Tudo, Vídeos, Screenshots, Favoritas).
- **Vídeos** na mesma fila: tocam sozinhos, sem som e em loop; toque para pausar e use o botão de alto-falante para ligar o som.
- **Lixeira do app:** grade com seleção, **Restaurar** (volta para a fila, ainda sem decisão) e **Excluir** de vez, com a confirmação do próprio Android (`MediaStore.createDeleteRequest`), em lotes de até 1.000 itens. O app só registra como apagado o que o sistema realmente removeu.
- **Progresso e espaço liberado** no idioma do celular ("45,3 MB liberados até agora" em português, "45.3 MB freed so far" em inglês).

### Tela principal

<p align="center">
  <img src="docs/screenshots/home.png" alt="Tela principal do PhotoCleaner" width="300">
</p>

> **Atenção:** "Excluir" **apaga os arquivos de verdade**, sem passar pela lixeira do Android (depois da sua confirmação na janela do sistema). Se você usa o Google Fotos com backup, **a cópia na nuvem continua lá**; o app não a remove. Para experimentar com segurança, use o botão **"Gerar 20 fotos de teste"** do build de debug (veja abaixo).

## Ferramentas necessárias

| Ferramenta | Para quê | Observação |
|---|---|---|
| **JDK 17** | compilar | O projeto usa Java 17. |
| **Android SDK** com a plataforma **`android-37.2`** e as `platform-tools` (**`adb`**) | compilar e instalar | Pelo Android Studio (recente) ou por `sdkmanager "platforms;android-37.2" "platform-tools"`. Aceite as licenças (`sdkmanager --licenses`). |
| **Gradle** | build | Nada a instalar: o wrapper (`./gradlew`) baixa o Gradle 9.6.0. |
| **Celular Android 11 ou mais novo** (API 30+) | rodar o app | Testado em um Redmi Note 13 com Android 15. Precisa de **depuração USB** ou **depuração por Wi-Fi** ligada. |
| `ffmpeg` (opcional) | regenerar o vídeo e o GIF do README | Só se você for refazer `docs/`. |

Na primeira compilação o Gradle baixa o próprio Gradle, o plugin do Android e as bibliotecas, então é preciso internet. Não há Docker nem contas externas envolvidas.

## Como instalar

1. Clone o repositório:
   ```bash
   git clone <url-do-repositório> PhotoCleaner
   cd PhotoCleaner
   ```
2. Diga ao Gradle onde está o Android SDK. O Android Studio faz isso sozinho; sem ele, crie o arquivo `local.properties` (ele não é versionado):
   ```properties
   sdk.dir=/caminho/para/Android/Sdk
   ```
3. Conecte o celular.
   - **Por USB:** ative as *Opções do desenvolvedor* e a *Depuração USB*, ligue o cabo e aceite a chave RSA no celular.
   - **Por Wi-Fi (Android 11+):** em *Opções do desenvolvedor > Depuração por Wi-Fi*, toque em *Parear dispositivo com código de pareamento* e rode:
     ```bash
     adb pair IP:PORTA_DE_PAREAMENTO      # digite o código de 6 dígitos
     adb connect IP:PORTA_DA_DEPURACAO    # a porta aparece na tela principal da depuração por Wi-Fi
     ```
   Confira com `adb devices`: o aparelho deve aparecer como `device`. A porta da depuração por Wi-Fi muda quando ela é reiniciada.
4. Compile e instale:
   ```bash
   ./gradlew installDebug
   ```
   Havendo mais de um aparelho conectado, escolha com `ANDROID_SERIAL=<serial> ./gradlew installDebug`.
5. Abra o **PhotoCleaner** e conceda o acesso a **fotos e vídeos**. Escolha "permitir todas": com a opção "selecionar fotos" o app vê só o que você compartilhar.

Para gerar o APK sem instalar: `./gradlew assembleDebug` (saída em `app/build/outputs/apk/debug/`). O build `release` (`./gradlew assembleRelease`, com R8: cerca de 6 MB) sai **assinado** com a chave de `~/.photocleaner/keystore.properties` (linhas `storeFile`, `storePassword`, `keyAlias`, `keyPassword`; o arquivo e o `.jks` ficam **fora do repositório** e é preciso guardar uma cópia, porque sem a chave não dá para atualizar o app depois). Para criar a chave: `keytool -genkeypair -keystore ~/.photocleaner/release.jks -alias photocleaner -keyalg RSA -keysize 4096 -validity 36500`. Sem esse arquivo o release sai assinado com a chave de debug, e `-PsignWithDebug` força isso para testar o release por cima de um build debug sem perder os dados (uma chave diferente exige desinstalar, o que apaga o banco do app).

## Como testar

### Testes automatizados (sem celular)

```bash
./gradlew testDebugUnitTest
```

Rodam na JVM: **602 testes** (JUnit, coroutines-test, Robolectric e Room em memória), incluindo a migração do banco e o `ArchitectureTest`, que falha se uma camada importar outra que não deveria. O relatório fica em `app/build/reports/tests/testDebugUnitTest/index.html`. Para uma classe só: `./gradlew testDebugUnitTest --tests '*TrashViewModelTest*'`. Para conferir que o código compila também no build de release: `./gradlew assembleDebug compileReleaseKotlin`.

> Os testes instrumentados (`connectedAndroidTest`) **não** são usados: o Gradle desinstala o app ao terminar, o que apagaria o banco de decisões e as permissões do aparelho.

### Teste manual seguro, no celular

O build de **debug** tem, no fim da tela inicial, a seção *Ferramentas de teste* com o botão **"Gerar 20 fotos de teste"**. Ele cria 20 imagens coloridas ("TESTE 01"...) em `Pictures/PhotoCleanerTest` e já as põe na lixeira, para você exercitar tudo sem tocar nas suas fotos:

1. Toque em **Gerar 20 fotos de teste** (uma vez só) e abra a **lixeira** (ícone no canto da tela inicial): as 20 estão lá.
2. **Restaurar** algumas: elas voltam para a fila e aparecem primeiro em *Tudo*, por serem as mais novas.
3. Em *Tudo*, arraste uma para a direita e outra para a esquerda; toque em **Desfazer**.
4. Na lixeira, selecione fotos de teste e toque em **Excluir N**: o Android mostra "Allow PhotoCleaner to delete N photos?" com os nomes `photocleaner_test_*.jpg`. Ao permitir, elas somem da galeria e o contador de espaço liberado sobe.

Este botão não existe no build de release.

### Inspecionar o banco de decisões (opcional)

O banco é o `photocleaner.db` (Room). Para copiá-lo ao computador e ler com `sqlite3`:

```bash
adb exec-out run-as dev.photocleaner cat databases/photocleaner.db > photocleaner.db
sqlite3 photocleaner.db "select decision, mediaType, count(*) from media_decision group by 1,2;"
```

Funciona só no build de debug. Evite `adb shell pm clear dev.photocleaner`: apaga todas as suas decisões.

## Estrutura do código

Kotlin e Jetpack Compose, em camadas que apontam para o domínio (detalhes em [`ARCHITECTURE.md`](app/ARCHITECTURE.md)):

```
app/src/main/java/dev/photocleaner/
  domain/      Kotlin puro: modelos, interfaces de repositório, WriteCoordinator, SelectionState
  data/        Room (decisões) e MediaStore (galeria): implementações dos repositórios
  platform/    Pedidos do sistema (confirmação de exclusão), endereços de mídia
  feature/     Uma pasta por tela: home, explore, months, review, gallery, albums, similar, reviewed, trash, settings, permission, stats
  ui/          Componentes compartilhados, formatação por idioma e tema
  navigation/  Navegação entre as telas e as fábricas dos ViewModels (única raiz de composição das telas)
```

Tecnologias: Navigation Compose, Room (com migrações automáticas), Coil 3 (imagens e quadros de vídeo), Media3/ExoPlayer, Robolectric.

## Roteiro

Pronto: revisão por arrastar e botões, desfazer, retomar, tela inicial com categorias e meses, lixeira com exclusão real, vídeos, a reorganização de arquitetura, a galeria em grade como modo de cada escolha, **Itens revisados** (o que foi mantido, para restaurar ou excluir) e **fotos parecidas**, em duas telas:

- **Fotos parecidas câmera:** rajadas da pasta Câmera, agrupadas pela data de captura (até 10 segundos entre uma foto e a anterior), com a mais nítida sugerida.
- **Fotos parecidas gerais:** as demais fotos (WhatsApp, Instagram, capturas de tela...), que não guardam a data de captura. Aqui a semelhança vem de uma impressão digital da imagem (hash perceptual de 256 bits), calculada uma vez (cerca de 1,5 minuto para 10 mil fotos) e guardada no banco; a sugerida é a de maior resolução e tamanho. É uma estimativa e pode conter erros, por isso a tela avisa e nada vem marcado para exclusão: um botão em cada grupo (e um geral, no topo) marca todas menos a sugerida.

- **Favoritas:** o coração (na revisão, no visualizador, na seleção da grade e nas fotos parecidas) marca a foto como favorita no sistema, sem mover o arquivo; "Favoritas" na tela inicial reúne todas, e uma favorita continua em Tudo, na sua categoria e no seu álbum. Em **Ajustes** o app pede o acesso de gerenciamento de mídia, que dispensa a confirmação do Android a cada ação (e, com ele, o app pede a sua própria confirmação antes de excluir de vez).

- **Álbuns:** listas que ficam só no app (como as Favoritas): "Adicionar a álbum" na seleção da grade, no visualizador e na revisão, com capa e nome. Nada é movido nem copiado, então vale para fotos de qualquer app (inclusive as do WhatsApp em `Android/media`, que o Android não deixa mover) e a foto continua nas suas pastas e categorias. Um item pode estar em vários álbuns. No álbum, "Tirar do álbum" e "Excluir" (lixeira, que também tira do álbum). Os álbuns não aparecem na galeria do celular.

- **Compartilhar:** "Compartilhar" abre a folha do Android com os apps instalados. Fica no menu "⋮ Mais ações" da seleção da grade e do visualizador, e ao lado do coração na revisão (onde não decide nem avança). Nada é copiado nem pede permissão nova; até 100 itens por vez.

- **Foto do dia (widget):** um widget da tela inicial com uma foto sua por dia, com botões para outra foto (↻) e para mandar esta para a lixeira (✕, restaurável). Tocar na foto abre no visualizador do app. Você escolhe de onde vêm as fotos em "Foto do dia" na Home: todas as fotos, ou categorias, álbuns, favoritas e "só as que mantive" (vídeos e itens da lixeira nunca entram). A foto só muda quando o dia muda. Em celulares Xiaomi é preciso ligar "Inicialização automática" e "Atalhos na tela inicial" para o app; a tela explica e leva às configurações.

- **Cofre privado:** fotos e vídeos numa área só do app, que a galeria e outros apps não enxergam. "Mover para o cofre" (menu ⋮ da grade e do visualizador) **copia** o item, confere a cópia byte a byte (SHA-256) e só então **apaga o original**; isso funciona até para arquivos do WhatsApp, que o Android não deixa o app mover. O app confirma antes, com os nomes dos itens. O cofre abre com a senha, o padrão ou a digital do celular e tranca de novo depois de 30 s fora do app; a tela do cofre não aparece em capturas. "Restaurar" devolve o item à pasta original (ou a uma pasta do cofre, para pastas de outros apps) e "Excluir de vez" apaga. Desinstalar o app ou limpar os dados apaga o cofre; a cópia no Google Fotos, se houver, continua lá.

- **Idiomas (inglês e português):** o **inglês é o padrão**. Com o celular em qualquer português (Brasil, Portugal...) o app aparece em português; em qualquer outro idioma, em inglês, com números e datas no formato inglês (`11,451`, `December 2026`; um celular em espanhol vê inglês, não meses em espanhol). No Android 13 ou mais novo dá para escolher o idioma só do app nas configurações. Escreva o texto novo em inglês em `res/values/strings.xml` e traduza no mesmo commit em `res/values-pt/strings.xml`; o teste `StringsParityTest` falha se faltar uma tradução, um plural ou um marcador (`%1$s`). Nomes de produto (WhatsApp, PhotoCleaner) não se traduzem, e os textos das ferramentas só do build debug ficam em português. Números e datas passam por `Fmt`, nunca por formatação fixa.
- **Nível de revisor e parabéns:** Iniciante antes de 200 itens revisados, Médio antes de 1.000, Avançado a partir daí, e Master ao revisar todos os itens do celular (o maior total fica gravado, então o nível não cai se itens voltarem à revisão). O nível aparece na tela inicial, na mesma linha do nome do app, no canto direito ("Nível: Iniciante"). Uma mensagem de parabéns (com o número de itens, o nível e um botão "Avaliar na Play Store") aparece uma vez ao chegar a 200, 1.000 e 2.000 itens, ao revisar um mês completo e ao revisar tudo; quando mais de uma coincide, aparecem uma por vez. Vale para a revisão item a item (tela de seleção), não para as ações em lote da galeria.
- **Sobre e Perguntas frequentes:** duas telas em Ajustes. "Sobre" conta por que o app existe, que ele continuará gratuito e livre, como sugerir ideias (comentário na Play Store) e leva ao código no GitHub; "Perguntas frequentes" tem respostas que expandem (Google Fotos, fotos parecidas, IA, como apagar, cofre).
- **Datas:** o mês de cada item vem da data de captura; quando ela falta (o WhatsApp a apaga), vem da data escrita no nome do arquivo (`IMG-20200822-WA0002.jpg`, `PXL_20240105_...`, `Screenshot_2023...`), e só então da data em que o arquivo foi adicionado ao celular, que num aparelho restaurado cai toda no mês da restauração.
- **Não são fotos:** achar memes, figurinhas, prints, documentos, comprovantes e artes no meio das fotos. Cada imagem recebe uma nota de 0 a 1 que combina a pasta/nome (prints), o EXIF de câmera (foto), medidas dos pixels da miniatura (áreas lisas, poucas cores, bordas duras) e a parcela da imagem coberta por texto, lida pelo ML Kit (Google Play Services, no aparelho, sem internet). O texto, a parte lenta, só é lido quando pode mudar o resultado. Os pesos foram ajustados em duas rodadas de marcação no próprio celular (precisão de cerca de 90% a 99% do que a tela mostra; algumas não-fotos escapam de propósito). A lista aparece assim que 500 imagens foram analisadas (cerca de 1,5 minuto na primeira vez, ordenadas pela nota) e o resto, cerca de 12 minutos para 11 mil imagens, segue em segundo plano enquanto a tela está aberta, com uma barra fina de progresso no topo; os achados novos entram no fim da grade, sem mexer no que já está na tela. Cada bloco de 50 é gravado no banco (versão 8): ao sair no meio, a próxima abertura mostra o que já havia e continua dali, e as fotos adicionadas desde então ficam no fim da fila (a fila vai por id crescente). A tela tem filtros (Prints, Com texto, Gráficos), seleção e envio à lixeira com desfazer.
- **Lembrete de novas mídias:** a cada 50 fotos ou vídeos adicionados ao celular o app manda uma notificação ("Você acrescentou 50+ arquivos de mídia recentemente..."). Um trabalho do WorkManager confere de 6 em 6 horas, só com uma contagem (`DATE_ADDED` depois do último aviso ou da última vez que você abriu o app), sem carregar a galeria. Vem ligado: na primeira abertura um diálogo explica e pede a permissão de notificações (Android 13+), e um interruptor em Ajustes liga e desliga.
- **Ordem e permissão:** um botão ao lado do seletor Revisão | Galeria escolhe recentes ou antigas primeiro (lembrado entre aberturas), e a tela de permissão já abre em "Abrir configurações" depois da última negação.

- **Redesign (revisão de design do Canva):** textos de pelo menos 14 sp e alvos de toque de 48 dp; desfazer em azul tonal igual nos dois temas; na revisão, data, tamanho, pasta, aviso de fotos parecidas, "2 / 11.454", MB liberados e a dica de deslizar; em *Fotos em sequência* e *Fotos semelhantes* nada vem marcado, com barra fixa ("Selecionar sugeridas", "Excluir N · X MB") e "Manter a melhor" por grupo; lixeira com resumo e estado vazio; itens mantidos sem "excluir tudo"; Ajustes e Perguntas frequentes em cartões; meses com miniatura e barra do que já foi revisado; selecionar na galeria mostra "N itens · X MB" e os botões com nome; "Alterar capa" do álbum com folha de escolha.
- **Tema claro ou escuro:** um interruptor em Ajustes (como o lembrete). Enquanto você não mexe, o app segue o celular; ao escolher, a escolha vale em todo o app, inclusive nas barras do sistema, e fica gravada.
- **Ícone novo:** cartão e selos maiores, fundo no azul da marca e versão monocromática para o ícone temático do Android 13+.

Próximos passos: distribuição (Play Store, se fizer sentido).

## Privacidade

O app não tem conta, anúncios nem acesso à Internet: suas fotos e vídeos ficam no celular. A política completa, em inglês e português, está em [`PRIVACY.md`](PRIVACY.md) (URL pública: <https://github.com/Akin-Genesio/PhotoCleaner/blob/main/PRIVACY.md>).

## Licença

Copyright (C) 2026 Akin Genesio.

O PhotoCleaner é **software livre**, distribuído sob a **Licença Pública Geral GNU (GNU GPL), versão 3 ou, a seu critério, qualquer versão posterior** (SPDX: `GPL-3.0-or-later`). O texto completo está em [`LICENSE`](LICENSE). Há também uma **permissão adicional** (GPL-3.0, seção 7) para ligar o programa ao Google Play Services e ao ML Kit, usados no reconhecimento de texto de "Não são fotos": veja [`ADDITIONAL-PERMISSION.md`](ADDITIONAL-PERMISSION.md). Ela não torna o código do app proprietário.

Na prática: você pode usar, estudar, copiar e modificar o app, inclusive para distribuir. Se distribuir uma cópia ou uma versão modificada, ela precisa continuar sob a mesma licença, com o código-fonte disponível para quem a receber. Ninguém pode transformar este código em software fechado. O app é gratuito, e qualquer função nova também será.

Contribuições são bem-vindas e entram sob a mesma licença: veja [`CONTRIBUTING.md`](CONTRIBUTING.md). Todo arquivo de código começa com uma linha `SPDX-License-Identifier` e o aviso de copyright; mantenha isso nos arquivos novos.

Este programa é distribuído na esperança de que seja útil, mas **sem nenhuma garantia**, nem mesmo a garantia implícita de comercialização ou de adequação a um propósito específico. As bibliotecas que o app usa têm licenças próprias (em sua maioria Apache-2.0, compatível com a GPL-3.0); o reconhecimento de texto do ML Kit vem do Google Play Services e não é software livre.
