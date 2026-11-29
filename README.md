# Atividade Caixa Branca — Cenário 2: Estoque por arquivo CSV

> Relatório técnico da atividade de análise estática, modelagem de fluxo de controle, complexidade ciclomática, caminhos básicos e testes sobre um código Java legado.

---

## Identificação

**Aluno:** Matheus Rodrigues 
**RA:** 252231 
**Curso:** ADS  
---

# 1. Introdução e cenário

O cenário atribuído foi o **2 — estoque por arquivo CSV**. O código-base é a classe `EstoqueArquivo`, com dois métodos principais:

- `consultarQuantidade(String codigo)`: abre o `estoque.csv`, procura a linha do produto e devolve a quantidade;
- `registrarSaida(String codigo, int quantidade)`: chama `consultarQuantidade`, verifica se há saldo e grava a saída em `movimentacoes.txt`.

O formato esperado do `estoque.csv` é uma linha por produto, no formato `codigo;quantidade`:

```text
P001;10
P002;5
```

O trabalho foi dividido em: análise estática do original, modelagem dos grafos de fluxo, cálculo de V(G), caminhos básicos, testes (contra o original e contra a versão revisada) e comparação entre as duas versões.

> **Observação sobre o código-base:** o print fornecido termina na linha 41 (fim de `registrarSaida`). O código foi transcrito exatamente como está, acrescentando apenas a chave `}` da linha 42 que fecha a classe. Todas as referências de linha deste relatório seguem a numeração de `original/EstoqueArquivo.java`.

## Estrutura do repositório

```text
atividade-caixa-branca/
├── original/                  código-base sem alterações (EstoqueArquivo.java)
├── revisado/                  versão corrigida (EstoqueArquivo.java + EstoqueException.java)
├── testes/
│   ├── original/              ExecutorOriginal.java e TesteOriginal.java
│   ├── revisado/              TesteRevisado.java
│   ├── executar-testes.sh     script para Linux/macOS/Git Bash
│   └── executar-testes.bat    script para Windows
├── diagramas/                 grafos em PNG + arquivo-fonte .dot (Graphviz)
├── evidencias/                saida-testes.txt e demonstracao-original.txt
├── PLANO_DE_TESTE.xlsx        aba CAIXA BRANCO (ESTÁTICO) preenchida
└── README.md
```

---

# 2. Como executar

**Pré-requisito:** JDK 17 ou superior (testado com OpenJDK 21.0.13). Os testes usam `Stream.toList()` (Java 16+) e `String.isBlank()` (Java 11+) no código revisado. Nenhuma biblioteca externa é necessária: não precisa de Maven, Gradle nem internet.

Linux / macOS / Git Bash:

```bash
./testes/executar-testes.sh
```

Windows (cmd):

```bat
testes\executar-testes.bat
```

O script compila as duas versões em `build/` (uma pasta de cada vez, porque existem duas classes chamadas `EstoqueArquivo`), executa primeiro os testes do original e depois os do revisado. A saída completa da execução está em [`evidencias/saida-testes.txt`](evidencias/saida-testes.txt).

> O script passa `-Dstdout.encoding=UTF-8`, propriedade reconhecida a partir do Java 19. Em versões anteriores os testes rodam normalmente, mas os acentos podem aparecer trocados no terminal.

## Como usar a versão corrigida

```java
EstoqueArquivo estoque = new EstoqueArquivo(Path.of("estoque.csv"), Path.of("movimentacoes.txt"));
int saldo = estoque.consultarQuantidade("P001");
boolean ok = estoque.registrarSaida("P001", 3);
```

O construtor sem parâmetros continua existindo e usa os mesmos nomes de arquivo do original.

## Como os testes do original foram feitos

O original usa caminhos fixos e relativos (`"estoque.csv"`), ou seja, sempre lê o arquivo da pasta onde a JVM foi iniciada. Para testá-lo sem alterar o código, criei o `ExecutorOriginal`, um `main` pequeno que chama os métodos e imprime `RESULTADO=...` ou `EXCECAO=...`.

O `TesteOriginal` cria uma pasta temporária para cada caso, monta o `estoque.csv` nela e executa o `ExecutorOriginal` como **processo separado**, com essa pasta como diretório de trabalho. Como cada chamada roda numa JVM nova, é possível ver o que realmente ficou gravado em disco quando o programa termina — foi assim que o defeito do log vazio apareceu.

Os testes do original verificam o comportamento **correto/esperado**. Por isso vários deles falham de propósito: a falha é a evidência do defeito.

---

# 3. Análise estática (Etapa 1)

A análise completa está na planilha [`PLANO_DE_TESTE.xlsx`](PLANO_DE_TESTE.xlsx), aba **CAIXA BRANCO (ESTÁTICO)**, com localização, descrição, categoria, severidade com justificativa, risco e recomendação. Foram registradas **16 ocorrências** (2 críticas, 3 altas, 5 médias e 6 baixas):

| ID | Localização | Ocorrência | Categoria | Severidade |
|----|-------------|-----------|-----------|-----------|
| E01 | `registrarSaida` L32-33 | `FileWriter` nunca é fechado nem recebe `flush()`; retorna `true` mas o log fica com 0 bytes | Recursos externos / falha lógica | **Crítica** |
| E02 | `registrarSaida` L28-41 | O saldo do `estoque.csv` nunca é baixado; o mesmo item pode ser retirado infinitas vezes | Falha lógica | **Crítica** |
| E03 | `registrarSaida` L30 | Sem validação de quantidade: `-5 <= 10` é verdadeiro | Validação de entrada | **Alta** |
| E04 | `consultarQuantidade` L22-24 | `catch` vazio: arquivo ausente devolve 0, igual a "sem estoque" | Tratamento de exceções | **Alta** |
| E05 | `registrarSaida` L36-38 | `catch` vazio: erro de gravação devolve `false`, igual a "saldo insuficiente" | Tratamento de exceções | **Alta** |
| E06 | `consultarQuantidade` L13 | `BufferedReader` nunca é fechado | Recursos externos | Média |
| E07 | `consultarQuantidade` L16-18 | Linha sem `;` → `ArrayIndexOutOfBoundsException`; valor não numérico → `NumberFormatException` | Condições de borda / exceções | Média |
| E08 | ambos (L10, L28) | `codigo` não é validado (`null` é aceito) | Validação de entrada | Média |
| E09 | `registrarSaida` L33 | Código com `;` ou quebra de linha é concatenado direto no log e pode forjar registros | Segurança (injeção em arquivo) | Média |
| E10 | `registrarSaida` L29-35 | Verificação e escrita não são atômicas e não há sincronização (check-then-act) | Concorrência | Média |
| E11 | L13 e L32 | Caminhos `"estoque.csv"` e `"movimentacoes.txt"` fixos e relativos | Organização / testabilidade | Baixa |
| E12 | L13 e L32 | `FileReader`/`FileWriter` usam o charset padrão da plataforma | Boas práticas | Baixa |
| E13 | L17-18 | Sem `trim` nos campos; quantidade negativa no arquivo é aceita | Condições de borda | Baixa |
| E14 | Classe L8, L34 | `ultimaMovimentacao` é escrito mas nunca lido; guarda só o código | Estado dos atributos / redundância | Baixa |
| E15 | Classe | Sem Javadoc nos métodos, sem contrato de retorno, sem constantes | Documentação / legibilidade | Baixa |
| E16 | Classe | Uma única classe lê, decide e grava, sem ponto de injeção para simular falhas | Responsabilidades / testabilidade | Baixa |

## Pontos que sustentam as conclusões

**Documentação, nomenclatura e organização.** Os nomes são claros (`consultarQuantidade`, `registrarSaida`, `disponivel`), o que ajuda a leitura. O problema é a ausência de contrato: o retorno `0` pode significar "produto sem saldo", "produto não cadastrado" ou "não consegui ler o arquivo", e o `false` pode ser "sem saldo" ou "falhei ao gravar". Também não há constantes para o separador e para os nomes dos arquivos (E11, E15).

**Validação de entrada, estado e bordas.** `registrarSaida("P001", -5)` retorna `true`. `registrarSaida(null, 0)` também retorna `true`: `colunas[0].equals(null)` nunca é verdadeiro, a consulta devolve 0 e `0 <= 0` passa pelo `if` da L30. O atributo `ultimaMovimentacao` é atribuído na L34 mas não é lido em nenhum lugar (E03, E08, E14).

**Recursos externos e exceções.** Nenhum dos dois arquivos é fechado. No leitor isso apenas vaza descritor; no escritor é muito pior: o `FileWriter` guarda o texto em buffer interno e, como ninguém chama `close()` ou `flush()`, o conteúdo é descartado quando a JVM termina. Isso foi comprovado rodando o original numa pasta limpa ([`evidencias/demonstracao-original.txt`](evidencias/demonstracao-original.txt)):

```text
$ java ExecutorOriginal registrar P001 3
RESULTADO=true
$ ls -l movimentacoes.txt
-rw-r--r-- 0 bytes movimentacoes.txt
$ cat estoque.csv
P001;10
```

O método diz que deu certo, o log fica vazio e o estoque continua 10. Os dois `catch` vazios escondem qualquer erro de E/S (E01, E04, E05, E06).

**Segurança e lógica.** Não há SQL nem rede, mas há injeção em arquivo: como o código é concatenado direto (`codigo + ";" + quantidade`), um código como `P001;999\nP002` cria campos e linhas falsas no log. A falha lógica mais grave é a E02: o método se chama "registrar saída", mas não retira nada do estoque (E02, E09).

---

# 4. Grafos de fluxo de controle (Etapa 2)

Os grafos foram feitos em Graphviz. Os arquivos-fonte estão em `diagramas/*.dot` e as imagens em `diagramas/*.png`. Ambos foram construídos **sobre o código original**, antes de qualquer correção.

## Convenções adotadas

- Cada grafo tem um nó de entrada e um único nó de saída.
- Comandos sequenciais sem desvio ficam no mesmo nó (ex.: L16 e L17 no nó 4 de `consultarQuantidade`).
- No `while ((linha = leitor.readLine()) != null)`, a leitura e o teste ficam no mesmo nó de decisão (nó 3), pois o `readLine` é avaliado a cada volta como parte da condição. A saída falsa desse nó é o término do laço.
- O `break` (L19) tem nó próprio, e os `return` também, para aparecerem na topologia.
- No `registrarSaida`, o `return true` dentro do `try` vai direto ao nó de saída, sem passar pelo `return false` da L40.
- Arestas tracejadas em vermelho são desvios para o `catch`.
- Não há `switch` em nenhum dos dois métodos.

## Exceções e arestas excepcionais modeladas

| Método | Origem | Exceção | Aresta |
|---|---|---|---|
| `consultarQuantidade` | L13 `new FileReader(...)` | `FileNotFoundException` (subclasse de `IOException`) | a3: 2 → 7 |
| `consultarQuantidade` | L15 `readLine()` | `IOException` | a6: 3 → 7 |
| `registrarSaida` | L32 `new FileWriter(...)` | `IOException` | b5: 3 → 6 |
| `registrarSaida` | L33 `write(...)` | `IOException` | b7: 4 → 6 |

**Não modeladas:** `ArrayIndexOutOfBoundsException` (L18, linha sem `;`) e `NumberFormatException` (L18, valor não numérico). Nenhum `catch` dos métodos as captura, então elas não criam aresta para dentro do grafo: apenas abortam o método a partir do nó 5. Aparecem na análise estática (E07) e nos testes CT-O-06 e CT-O-07. Também não tratei `split` nem `ultimaMovimentacao = codigo` como fontes de exceção, porque na prática não lançam nada.

## Grafo 1 — `consultarQuantidade`

![Grafo consultarQuantidade](diagramas/consultarQuantidade.png)

| Nó | Linhas | Conteúdo |
|---|---|---|
| 1 | 10-12 | entrada, `quantidade = 0`, início do `try` |
| 2 | 13 | abre o `BufferedReader` / `FileReader` |
| 3 | 14-15 | `readLine()` + decisão do `while` |
| 4 | 16-17 | `split` + decisão do `if` |
| 5 | 18 | `parseInt` |
| 6 | 19 | `break` |
| 7 | 22-23 | `catch (IOException)` |
| 8 | 25 | `return quantidade` |
| 9 | — | saída |

Arestas: a1 (1→2), a2 (2→3), a3 (2→7, exc.), a4 (3→4, V), a5 (3→8, F), a6 (3→7, exc.), a7 (4→5, V), a8 (4→3, F), a9 (5→6), a10 (6→8), a11 (7→8), a12 (8→9).

## Grafo 2 — `registrarSaida`

![Grafo registrarSaida](diagramas/registrarSaida.png)

| Nó | Linhas | Conteúdo |
|---|---|---|
| 1 | 28-29 | entrada, chamada a `consultarQuantidade` |
| 2 | 30 | decisão `quantidade <= disponivel` |
| 3 | 31-32 | `try` + `new FileWriter` |
| 4 | 33 | `write` |
| 5 | 34-35 | `ultimaMovimentacao = codigo` + `return true` |
| 6 | 36-37 | `catch (IOException)` |
| 7 | 40 | `return false` |
| 8 | — | saída |

Arestas: b1 (1→2), b2 (2→3, V), b3 (2→7, F), b4 (3→4), b5 (3→6, exc.), b6 (4→5), b7 (4→6, exc.), b8 (5→8), b9 (6→7), b10 (7→8).

## Interação entre os dois métodos

O nó 1 de `registrarSaida` chama `consultarQuantidade`, então qualquer um dos 5 caminhos de `consultarQuantidade` pode ocorrer "dentro" dele. O enunciado pede um grafo por método, então não expandi um dentro do outro, mas a interação aparece nos testes. O exemplo mais claro: se o `estoque.csv` não existe, `consultarQuantidade` cai no `catch` e devolve 0 (caminho C1). Então `registrarSaida(codigo, 0)` vê `0 <= 0`, segue pelo caminho R2 e retorna `true`. Um erro de leitura no primeiro método vira uma "saída registrada com sucesso" no segundo.

---

# 5. Complexidade ciclomática

Fórmula: **V(G) = E − N + 2P**, com P = 1, pois cada grafo é um único componente conectado.

Convenção para fluxos excepcionais: cada ponto que pode desviar para um `catch` modelado conta como uma saída a mais do nó (uma decisão a mais).

## `consultarQuantidade`

- N = 9, E = 12, P = 1
- **V(G) = 12 − 9 + 2 = 5**

Verificação por decisões (para cada nó, saídas − 1):

| Nó | Saídas | Contribuição |
|---|---|---|
| 2 (abertura do arquivo) | normal + exceção | 1 |
| 3 (`while` / `readLine`) | V + F + exceção | 2 |
| 4 (`if`) | V + F | 1 |
| | **Total** | **4 → V(G) = 4 + 1 = 5** |

Verificação por regiões: o grafo é planar e tem 4 regiões internas (2→3→7 com 2→7; o laço 3→4→3; 3→4→5→6→8 com 3→8; 3→7→8 com 3→8) mais a região externa, total **5**.

Sem as exceções modeladas, restariam só o `while` e o `if` e V(G) seria 3. A diferença (2) é exatamente o número de arestas excepcionais (a3 e a6).

## `registrarSaida`

- N = 8, E = 10, P = 1
- **V(G) = 10 − 8 + 2 = 4**

Verificação por decisões:

| Nó | Saídas | Contribuição |
|---|---|---|
| 2 (`if`) | V + F | 1 |
| 3 (`new FileWriter`) | normal + exceção | 1 |
| 4 (`write`) | normal + exceção | 1 |
| | **Total** | **3 → V(G) = 3 + 1 = 4** |

Verificação por regiões: 3 internas (2→3→6→7 com 2→7; 3→4→6 com 3→6; 4→5→8 com 4→6→7→8) mais a externa = **4**.

Sem as exceções, só o `if` contaria e V(G) seria 2.

---

# 6. Caminhos básicos independentes

## `consultarQuantidade` (V(G) = 5 → 5 caminhos)

| Caminho | Nós | Condição de execução | Aresta nova |
|---|---|---|---|
| C1 | 1-2-7-8-9 | `estoque.csv` não existe | a3, a11 |
| C2 | 1-2-3-8-9 | arquivo existe, mas está vazio | a2, a5 |
| C3 | 1-2-3-4-5-6-8-9 | código está na 1ª linha | a4, a7, a9, a10 |
| C4 | 1-2-3-4-3-8-9 | 1 linha, código não encontrado (uma volta no laço) | a8 |
| C5 | 1-2-3-7-8-9 | arquivo abre, mas `readLine` lança `IOException` | a6 |

Cada caminho acrescenta ao menos uma aresta que os anteriores não cobriam, então o conjunto é linearmente independente e, juntos, cobrem as 12 arestas. Laços com mais voltas (ex.: código na 2ª linha = 1-2-3-4-3-4-5-6-8-9) são combinações desses caminhos e não entram no conjunto básico; mesmo assim esse caso foi testado (CT-O-05).

## `registrarSaida` (V(G) = 4 → 4 caminhos)

| Caminho | Nós | Condição de execução | Aresta nova |
|---|---|---|---|
| R1 | 1-2-7-8 | `quantidade > disponivel` | b3, b10 |
| R2 | 1-2-3-4-5-8 | saldo suficiente e gravação ok | b2, b4, b6, b8 |
| R3 | 1-2-3-6-7-8 | saldo ok, mas `new FileWriter` falha | b5, b9 |
| R4 | 1-2-3-4-6-7-8 | arquivo abre, mas o `write` falha | b7 |

---

# 7. Matriz de casos de teste e resultados

Cada caso roda numa pasta temporária nova, criada e apagada pelo próprio teste, com OpenJDK 21.0.13. A evidência de cada linha é a saída em [`evidencias/saida-testes.txt`](evidencias/saida-testes.txt).

## 7.1 Testes contra o original (`testes/original/TesteOriginal.java`)

| ID | Método | Caminho | Pré-condição (`estoque.csv`) | Entrada | Resultado esperado | Resultado observado | Situação |
|---|---|---|---|---|---|---|---|
| CT-O-01 | consultar | C3 | `P001;10`, `P002;5` | `P001` | 10 | 10 | Passou |
| CT-O-02 | consultar | C4 | `P001;10` | `P999` | 0 | 0 | Passou |
| CT-O-03 | consultar | C2 | vazio | `P001` | 0 | 0 | Passou |
| CT-O-04 | consultar | C1 | arquivo não existe | `P001` | erro sinalizado | retorna 0 em silêncio | **Falhou** |
| CT-O-05 | consultar | laço com 2 iterações | `P001;10`, `P002;5` | `P002` | 5 | 5 | Passou |
| CT-O-06 | consultar | C3 interrompido no nó 5 | `P001` (sem `;`) | `P001` | erro de dados tratado | `ArrayIndexOutOfBoundsException` | **Falhou** |
| CT-O-07 | consultar | C3 interrompido no nó 5 | `P001;abc` | `P001` | erro de dados tratado | `NumberFormatException` | **Falhou** |
| CT-O-08 | registrar | R2 | `P001;10` | `P001`, 3 | `true`, log `P001;3`, saldo 7 | `true`, log **vazio**, saldo 10 | **Falhou** |
| CT-O-09 | registrar | R1 | `P001;10` | `P001`, 11 | `false` | `false` | Passou |
| CT-O-10 | registrar | R2 (limite) | `P001;10` | `P001`, 10 | `true` | `true` | Passou |
| CT-O-11 | registrar | R2 (entrada inválida) | `P001;10` | `P001`, −5 | rejeitar | `true` | **Falhou** |
| CT-O-12 | registrar | C4 + R2 | `P001;10` | `P999`, 0 | rejeitar | `true` | **Falhou** |
| CT-O-13 | registrar | C4 + R2 | `P001;10` | `null`, 0 | rejeitar | `true` | **Falhou** |
| CT-O-14 | registrar | R2 duas vezes | `P001;10` | `P001`, 10 e de novo 10 | `true` e depois `false` | `true` e `true` | **Falhou** |
| CT-O-15 | registrar | R3 | `P001;10`, e `movimentacoes.txt` é uma **pasta** | `P001`, 1 | erro sinalizado | `false` (parece falta de saldo) | **Falhou** |

**Resumo: 6 passaram, 9 falharam** (CT-O-04, 06, 07, 08, 11, 12, 13, 14, 15). As 9 falhas são os defeitos da análise estática aparecendo na prática.

## 7.2 Testes contra o revisado (`testes/revisado/TesteRevisado.java`)

| ID | Método | O que cobre | Pré-condição | Entrada | Esperado | Observado | Situação |
|---|---|---|---|---|---|---|---|
| CT-R-01 | consultar | 1ª linha | `P001;10`, `P002;5` | `P001` | 10 | 10 | Passou |
| CT-R-02 | consultar | não encontrado | `P001;10` | `P999` | 0 | 0 | Passou |
| CT-R-03 | consultar | arquivo vazio | vazio | `P001` | 0 | 0 | Passou |
| CT-R-04 | consultar | arquivo ausente | sem arquivo | `P001` | `EstoqueException` | `EstoqueException` | Passou |
| CT-R-05 | consultar | 2ª linha | `P001;10`, `P002;5` | `P002` | 5 | 5 | Passou |
| CT-R-06 | consultar | linha sem `;` | `P001` | `P001` | `EstoqueException` citando "Linha 1" | idem | Passou |
| CT-R-07 | consultar | valor não numérico | `P001;abc` | `P001` | `EstoqueException` | idem | Passou |
| CT-R-08 | registrar | saída válida | `P001;10`, `P002;5` | `P001`, 3 | `true`, saldo 7, P002 intacto, log `P001;3` | idem | Passou |
| CT-R-09 | registrar | saldo insuficiente | `P001;10` | `P001`, 11 | `false`, nada alterado | idem | Passou |
| CT-R-10 | registrar | limite exato | `P001;10` | `P001`, 10 | `true`, saldo 0 | idem | Passou |
| CT-R-11 | registrar | quantidade negativa | `P001;10` | `P001`, −5 | `IllegalArgumentException` | idem | Passou |
| CT-R-12 | registrar | quantidade zero | `P001;10` | `P999`, 0 | `IllegalArgumentException` | idem | Passou |
| CT-R-13 | ambos | código nulo | `P001;10` | `null` | `IllegalArgumentException` | idem | Passou |
| CT-R-14 | registrar | saídas repetidas | `P001;10` | 10 e depois 10 | `true` e `false` | idem | Passou |
| CT-R-15 | registrar | log inacessível (pasta) | `P001;10` | `P001`, 1 | `EstoqueException` e saldo volta a 10 | idem | Passou |
| CT-R-16 | registrar | injeção no código | `P001;10` | `P001;999` e `P001\nP002` | `IllegalArgumentException` | idem | Passou |
| CT-R-17 | consultar | falha no `readLine` (test double) | `P001;10` | `P001` | `EstoqueException` | idem | Passou |
| CT-R-18 | registrar | falha no `write` (test double) | `P001;10` | `P001`, 4 | `EstoqueException`, saldo 10 | idem | Passou |
| CT-R-19 | consultar | espaços nos campos | ` P001 ; 10 ` | `P001` | 10 | 10 | Passou |
| CT-R-20 | consultar | saldo negativo no arquivo | `P001;-3` | `P001` | `EstoqueException` | idem | Passou |
| CT-R-21 | ambos | linha em branco no meio | `P001;10`, (vazia), `P002;5` | `P002`, 2 | 5, `true`, depois 3 | idem | Passou |
| CT-R-22 | registrar | concorrência | `P001;5` | 10 threads tirando 1 | 5 sucessos, saldo 0, 5 linhas no log | idem | Passou |

**Resumo: 22 passaram, 0 falharam.**

## 7.3 Testes que comprovam as correções

| Defeito | Teste que falha no original | Teste que passa no revisado |
|---|---|---|
| E01 — log não gravado | CT-O-08 | CT-R-08 |
| E02 — saldo não baixado | CT-O-08, CT-O-14 | CT-R-08, CT-R-10, CT-R-14 |
| E03 — quantidade inválida | CT-O-11, CT-O-12 | CT-R-11, CT-R-12 |
| E04 — erro de leitura escondido | CT-O-04 | CT-R-04, CT-R-17 |
| E05 — erro de gravação escondido | CT-O-15 | CT-R-15, CT-R-18 |
| E07 — dados malformados | CT-O-06, CT-O-07 | CT-R-06, CT-R-07, CT-R-20 |
| E08 — código nulo | CT-O-13 | CT-R-13 |
| E09 — injeção no log | (apenas estático) | CT-R-16 |
| E10 — concorrência | (apenas estático) | CT-R-22 |

## 7.4 Caminhos difíceis de induzir e test doubles

| Caminho | Dificuldade | Estratégia adotada |
|---|---|---|
| C1 (arquivo não existe) | fácil | basta não criar o `estoque.csv` |
| R3 (`FileWriter` falha ao abrir) | parece difícil, mas não é | criar uma **pasta** chamada `movimentacoes.txt`: o `FileWriter` não consegue abrir e lança `IOException` (CT-O-15 / CT-R-15) |
| C5 (`readLine` falha depois de abrir) | exigiria disco que falha no meio da leitura, queda de rede etc. | **não é possível no original**, porque o `FileReader` é criado dentro do método. No revisado, a abertura ficou no método `protected abrirLeitor()` e o CT-R-17 o sobrescreve com um *stub* cujo `Reader` lança `IOException` na leitura |
| R4 (`write` falha depois de abrir) | disco cheio, cota excedida | mesma ideia: o CT-R-18 sobrescreve `abrirEscritor()` com um `Writer` que lança `IOException` |

Outras opções seriam Mockito (mock de uma interface de repositório) ou um sistema de arquivos em memória como o Jimfs, mas optei por não depender de biblioteca externa. Portanto, **C5 e R4 não foram executados no original**; foram cobertos apenas na versão revisada, com test doubles.

---

# 8. Correções implementadas e comparação

O original está intacto em `original/`. A versão corrigida está em `revisado/EstoqueArquivo.java` e `revisado/EstoqueException.java`.

## O que mudou

1. **Arquivos sempre fechados** com try-with-resources, o que resolve o vazamento e o log vazio (E01, E06).
2. **`registrarSaida` agora baixa o saldo.** Lê o estoque, troca a linha do produto e regrava o CSV usando arquivo temporário e `Files.move` com `ATOMIC_MOVE`, para o CSV nunca ficar gravado pela metade (E02).
3. **Ordem das gravações:** primeiro atualiza o estoque, depois grava o log. Se o log falhar, o estoque volta ao conteúdo anterior e uma `EstoqueException` é lançada, evitando divergência entre os dois arquivos (CT-R-15, CT-R-18).
4. **Sem `catch` vazio.** `IOException` vira `EstoqueException` com mensagem e causa. O `false` fica reservado a "saldo insuficiente" e o `0` a "produto não cadastrado" (E04, E05).
5. **Validação de entrada:** código obrigatório e restrito a `[A-Za-z0-9_-]`, o que também elimina a injeção no log; quantidade deve ser maior que zero (E03, E08, E09).
6. **Leitura do CSV mais robusta:** `trim` nos campos, linhas em branco ignoradas e erro identificando a linha para formato inválido, número inválido ou negativo (E07, E13).
7. **`synchronized`** nos métodos públicos, para que verificação e baixa aconteçam juntas (E10).
8. **Caminhos recebidos no construtor** e charset UTF-8 explícito; o construtor sem parâmetros foi mantido por compatibilidade (E11, E12).
9. **`getUltimaMovimentacao()`**, atualizado somente depois que tudo foi gravado (E14).
10. **Javadoc** nos métodos públicos explicando retorno e exceções (E15), e abertura de leitor/escritor isolada em métodos `protected` para permitir test doubles (E16).

## Antes × depois

| Critério | Original | Revisado |
|---|---|---|
| Segurança | aceita qualquer código; permite forjar linhas no log | whitelist de caracteres no código |
| Confiabilidade | log não é gravado, saldo nunca baixa, saldo negativo aceito | saldo baixado de forma atômica, log gravado, rollback se o log falhar |
| Tratamento de erros | 2 `catch` vazios; exceções genéricas escapando | exceções com mensagem e causa; `IllegalArgumentException` para entrada inválida |
| Recursos | nenhum arquivo é fechado | try-with-resources em tudo |
| Legibilidade | retornos ambíguos, sem documentação | contrato documentado, constantes, métodos auxiliares pequenos |
| Testabilidade | caminhos fixos; C5 e R4 impossíveis de testar | caminhos injetáveis; todos os caminhos testados |
| Testes | 6 de 15 passam | 22 de 22 passam |

## Complexidade ciclomática do revisado

Mesma convenção do original: cada decisão e cada desvio para `catch` contam 1. Exceções que apenas propagam ao chamador não contam, pois não criam aresta dentro do método.

| Método | Original | Revisado | Decisões no revisado |
|---|---|---|---|
| `consultarQuantidade` | 5 | 4 | `for`, `if` de linha em branco, `if` de código igual |
| `registrarSaida` | 4 | 4 | `if` quantidade ≤ 0, `if` saldo insuficiente, `catch` do log |

O V(G) dos métodos principais ficou igual ou menor, mas a classe como um todo cresceu: leitura de arquivo, regravação atômica, validação e conversão foram para métodos auxiliares (`lerLinhas`, `gravarEstoque`, `atualizarSaldo`, `separar`, `converterQuantidade`, `validarCodigo`), cada um com V(G) pequeno. Isso confirma o que o enunciado comenta: é possível melhorar bastante o código sem reduzir a complexidade total. A diferença é que cada decisão agora existe por um motivo (validar, tratar erro, desfazer) e não fica escondida num `catch` vazio.

---

# 9. Limitações

- Não usei JUnit para que o projeto rode apenas com o JDK. Os testes são um programa repetível próprio, com `[PASSOU]`/`[FALHOU]` e resumo no final.
- O `synchronized` protege apenas threads da mesma JVM. Com dois processos mexendo no mesmo CSV ao mesmo tempo ainda pode haver problema; seria necessário `FileLock` ou, de forma mais realista, trocar o CSV por um banco de dados.
- O rollback entre `estoque.csv` e `movimentacoes.txt` não é uma transação de verdade. Se a máquina desligar exatamente entre as duas gravações, o estoque pode ficar baixado sem o log.
- O revisado não aceita linha de cabeçalho no CSV (o original também não aceitava).
- Os caminhos C5 e R4 não foram executados no original, apenas no revisado com test doubles (seção 7.4).
- `Files.move` com `ATOMIC_MOVE` depende do sistema de arquivos. Foi testado em Linux; onde não houver suporte, o Java lança `AtomicMoveNotSupportedException`, que viraria `EstoqueException`.
- As exceções não verificadas (`ArrayIndexOutOfBoundsException` e `NumberFormatException`) não foram modeladas como arestas nos grafos (seção 4).

---

# 10. Conclusão

O código-base é curto, mas os dois métodos têm defeitos sérios que um teste de "caminho feliz" não pegaria olhando só o retorno: `registrarSaida` responde `true` e mesmo assim não grava o log nem baixa o estoque. Isso só apareceu porque os testes verificaram o estado dos arquivos depois da execução e porque cada execução do original rodou numa JVM separada.

A modelagem dos grafos mostrou que os desvios de exceção são caminhos reais: elevam o V(G) de 3 para 5 em `consultarQuantidade` e de 2 para 4 em `registrarSaida`, e são justamente os caminhos onde o original esconde erros. Dois deles (C5 e R4) não podem ser testados no original, o que já indica baixa testabilidade.

Na versão revisada, todos os caminhos foram exercitados e os 22 testes passaram.

## Referências

- MCCABE, T. J. A Complexity Measure. *IEEE Transactions on Software Engineering*, v. SE-2, n. 4, 1976.
- PRESSMAN, R. S.; MAXIM, B. R. *Engenharia de Software: uma abordagem profissional*. 9. ed. AMGH, 2021 (capítulo sobre teste de caixa-branca e caminho básico).
- Oracle. *The try-with-resources Statement* (Java Tutorials).
- Oracle. Documentação de `java.nio.file.Files` e `java.io.FileWriter` (Java SE 21).


Diagramas
