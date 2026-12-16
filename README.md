<!-- coderabbit-ai-generated:v1 -->

<!-- coderabbit-ai-generated-section:v1:6c80e3983568686fcd06b3be2a95764eea3dddf51b937082b44fda57fb1035f1 -->

# Donut Quick Buy Ultimate · Fabric 1.18.2

Loja e economia em português para Minecraft Java. O servidor calcula os preços, entrega os lotes, confirma a mineração e salva as contas. A tela usa o nome localizado e o ícone do próprio item.

## Instalar e jogar

1. Use **Minecraft Java 1.18.2**, **Java 17**, **Fabric Loader 0.16.10** e a distribuição completa do **Fabric API 0.76.0+1.18.2**.
2. Coloque `donut-quickbuy-1.3.0+1.18.2.jar` e o Fabric API em `mods/` da instância. Ao atualizar, remova o JAR anterior do Quick Buy. Em multiplayer, instale os mesmos arquivos no servidor e nos clientes. Em singleplayer, basta a instância local. Os arquivos de fontes e testes não são mods para instalar.
3. Entre em um mundo. Abra com **B**, `/quickbuy` ou `/shop`. Troque a tecla em Opções → Controles → Donut Quick Buy. A conta inicial tem $25.000.
4. Role sobre a coluna esquerda para navegar pelas categorias e sobre a lista para navegar pelos itens. Busque pelo nome ou ID. Passe sobre o ícone para ver encantamentos e conteúdo do kit. Clique na estrela para salvar um favorito.
5. Selecione a linha, ajuste a quantidade com − ou + (Shift: 10 por vez) ou escolha 64. Confira o total. Compras a partir de $10.000 pedem um segundo clique em até três segundos. A compra falha sem desconto se faltar saldo ou espaço para qualquer parte do lote. A venda aparece apenas para itens aceitos e exige o mesmo item sem NBT extra.
6. Para encantar, segure o equipamento na mão principal, abra Encantamentos e escolha **Aplicar**. A loja valida o tipo do equipamento e aplica o nível diretamente. As combinações incompatíveis usam os efeitos e limites de cálculo do Minecraft, inclusive o teto de redução de dano. Fortuna e Toque Suave seguem as regras de loot vanilla; prefira as variantes separadas.

7. Para montar **Meu kit**, escolha um item e clique em **+ Kit**, ou vá a **Kits** e use **Copiar** para substituir a seleção pelo modelo. Em **Meu kit**, altere a quantidade e clique em **Salvar**; o × remove a linha. Cada jogador tem uma receita por mundo. O preço é a soma das ofertas individuais atuais, mesmo que o modelo original tenha desconto. O botão **Comprar kit** entrega tudo de uma vez. Encantamentos aplicados à mão não entram em receitas.

## Atualizar da versão 1.1

O item removido da versão anterior desaparece do inventário. Receitas pessoais conservam os demais itens e o saldo não muda. Um preset de kit no JSON que ainda referencie esse item é desativado, com aviso no log, até o administrador editar a configuração. Favoritos e contadores de outros itens são preservados.

## Comandos

| Comando | Ação |
| --- | --- |
| `/quickbuy help`, `/shop`, `/kits` | Ajuda, catálogo e kits |
| `/balance`, `/money` | Saldo da conta do mundo |
| `/pay <jogador> <valor>` | Transfere um inteiro positivo a outro jogador conectado |
| `/sell [quantidade]` | Vende o tipo da mão principal; sem argumento usa a quantidade da pilha |
| `/xpconvert` ou `/xpconvert <pontos>` | Troca dez níveis ou pontos individuais. Há botões equivalentes na loja |
| `/quickbuy history`, `/quickbuy orders`, `/quickbuy progress` | Extrato, compras e progresso de desafios/evento |
| `/rob <jogador>` | Tenta roubar um jogador no mesmo mundo a até oito blocos |
| `/robbery prepare`, `/robbery run`, `/robbery history` | Paga a preparação, executa o Grande Roubo ou consulta o histórico |
| `/givekit <jogador> <kit>` | Operador nível 2: entrega sem cobrar. Opções padrão: `crystal`, `anchor`, `full`, `survival` |
| `/adminmoney <jogador> <saldo>` | Operador nível 2: **substitui** o saldo |
| `/quickbuy reload` | Operador nível 2: relê a configuração, cancela minerações especiais e invalida telas antigas |

Contas por UUID em `<mundo>/data/quickbuy.dat`, compartilhadas pelas dimensões desse mundo. Inventário, equipamentos e baús usam a persistência vanilla. Há até 100 favoritos, 40 posições em Mais comprados e 24 registros recentes por histórico. As contas usam valores inteiros até 10¹⁵.

## Mineração

As picaretas Rápida, Muito rápida e Extrema trabalham no plano da face atingida. Há variantes de Fortuna e Toque Suave. A quebra dos vizinhos passa pelo gerenciador do servidor; blocos com entidade de bloco, sem ferramenta adequada, protegidos ou inquebráveis são ignorados. Durabilidade segue a regra vanilla por bloco, incluindo Inquebrável. O modo instantâneo é opcional. Para retirar uma fornalha ou um baú, use uma ferramenta comum: a picareta 3×3 protege também o inventário sob a mira.

A **Bedrock Breaker** custa $50.000.000. Em sobrevivência, mantenha o ataque pressionado e a mira na Bedrock a até 4,5 blocos. Soltar, mudar de alvo, trocar a ferramenta ou perder as condições cancela o progresso. A Bedrock Breaker quebra apenas um bloco por vez. Por padrão, 100 ticks de servidor correspondem a 5 segundos a 20 TPS. O tempo real aumenta se o servidor estiver lento. O drop nasce junto ao jogador para evitar perda no vazio. O bloco pode ser colocado, guardado e vendido. No fundo do mundo, fique sobre um apoio fora da área que vai desaparecer.

## Configuração

O servidor cria `config/quickbuy.json` no primeiro mundo. O exemplo está em `config/quickbuy.example.json`. Edite o JSON e use `/quickbuy reload`. Um erro na recarga mantém a configuração anterior; na inicialização, corrija o arquivo indicado pelo log. Os valores das ferramentas compradas são gravados na pilha; mudanças de encantamento e eficiência afetam novas compras.

- `initial`, `defaultPrice`, `prices`, `sales`, `bedrockSell`, `maxBatch`, `confirmAt`: saldo inicial, preços e limites. Defina `confirmAt: 0` para dispensar confirmação. `sales` ajusta a revenda de itens simples, limitada ao preço de compra; para Bedrock use `bedrockSell`.
- `shop`, `rewards`, `exchange`, `robbery`, `heist`, `mining`, `instant`, `bedrock`: opções independentes. `mining` controla a área das picaretas comuns da loja. `disabled` oculta IDs, inclusive kits dependentes. `categories` substitui as categorias de um ID, por exemplo `"minecraft:obsidian": [1, 2, 22, 23]`.
- Categorias: 1 blocos, 2 construção, 3 recursos, 4 ferramentas, 5 espadas, 6 machados, 7 armaduras, 8 capacetes, 9 peitorais, 10 calças, 11 botas, 12 encantamentos, 13 poções, 14 comida, 15 redstone, 16 transporte, 17 utilidades, 18 drops, 19 Nether, 20 End, 21 decoração, 22 Crystal PvP, 23 sobrevivência, 24 especiais, 25 mineração especial. Favoritos é individual.
- `kits`: mapa nome → itens e quantidades. Use IDs vanilla com ou sem `minecraft:` ou IDs de ofertas, como `armor_pvp`, `supreme`, `fast_silk` e `heal`. Não aninhe kits. A oferta `kit/crystal`, por exemplo, soma as compras unitárias salvo override em `prices`. Kits com revenda direta superior ao custo são rejeitados.
- `enchantments`: mapa oferta → encantamentos. Exemplo: `"supreme": {"minecraft:sharpness": 9, "minecraft:looting": 5}`. Zero remove o encantamento. `maxEnchant` limita os presets e a aplicação direta. As três eficiências de mineração têm controle próprio em `efficiency`.
- `xpPoint`, `tenLevels`, `mobs`, `mobLimitPerMinute`, `challengeKills`, `challengeReward`: taxas, recompensas por ID e limite por jogador. Mobs sem entrada usam a vida máxima como base. Mortes causadas pelo jogador geram a recompensa. `eventMultiplier` multiplica a base entre `eventStartHour` e `eventEndHour` UTC, fim exclusivo. Horas iguais significam o dia todo. O desafio padrão paga a cada 50 abates elegíveis.
- `robberyChance`, `theftPercent`, `theftCap`, `cooldownSeconds`, `victimProtectionSeconds`, `penalty`: chance percentual, fração máxima do saldo, teto, espera, proteção da vítima e multa. O roubo comum transfere dinheiro. O Grande Roubo gera o prêmio `heistReward` após custo `preparation` e espera `preparationSeconds`. Se `heistTeamSize` for maior que 1, reúna a mesma equipe do placar num raio de 16 blocos, incluindo o líder. O iniciador recebe o prêmio ou paga a multa.
- `bedrockSeconds`, `bedrockDrop`, `durability`, `effects`, `operatorsOnly`, `prices.breaker`: tempo por bloco, drop, usos de Bedrock (0 = ilimitado), efeitos, exigência de operador e preço. `bedrockArea` de versões antigas é ignorado. Arquivos de configuração existentes mantêm o valor anterior de `bedrockSeconds`; para usar 5 segundos, ajuste-o para `5` e recarregue.

## GitHub Actions

O workflow `.github/workflows/build.yml` executa em pushes, pull requests e manualmente. Ele compila com Java 17, roda os testes de servidor e disponibiliza o JAR na seção **Artifacts** da execução concluída.

## Compilar e testar

Com JDK 17 e acesso às dependências, execute `./gradlew build` ou `gradlew.bat build`. O JAR remapeado fica em `build/libs/`. Use `./gradlew runClient` para jogar em desenvolvimento. Os testes de jogo são explícitos:

```sh
./gradlew runServer -PgameTest
./gradlew runClient -Psmoke
./gradlew runClient -Psmoke -Ppair
```

Em Linux sem tela, prefixe os comandos do cliente com `env ALSOFT_DRIVERS=null xvfb-run -a`. Execute um cenário por vez. O cliente cria um mundo descartável em `build/smoke-client`, com capturas em `screenshots/`. O teste de par inicia uma segunda JVM local e restringe a conexão a `127.0.0.1`. O servidor de testes usa `build/smoke-server` e gera `build/gametest.xml`. O código de teste fica em `src/test`, separado do mod distribuído. `./gradlew remapFixtures` cria o auxiliar de teste para um servidor de validação independente.

<!-- /coderabbit-ai-generated:v1 -->