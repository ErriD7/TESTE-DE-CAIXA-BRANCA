import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Stream;

public class TesteRevisado {

    interface Caso {
        void executar(Path pasta) throws Exception;
    }

    private static int passou = 0;
    private static final List<String> falhas = new ArrayList<>();

    public static void main(String[] args) throws Exception {
        System.out.println("=== Testes contra o código REVISADO ===");

        caso("CT-R-01", "consultar código na 1ª linha", pasta -> {
            EstoqueArquivo e = estoque(pasta, "P001;10", "P002;5");
            igual(10, e.consultarQuantidade("P001"));
        });

        caso("CT-R-02", "consultar código inexistente retorna 0", pasta -> {
            igual(0, estoque(pasta, "P001;10").consultarQuantidade("P999"));
        });

        caso("CT-R-03", "consultar com arquivo vazio retorna 0", pasta -> {
            igual(0, estoque(pasta).consultarQuantidade("P001"));
        });

        caso("CT-R-04", "arquivo de estoque inexistente lança EstoqueException", pasta -> {
            EstoqueArquivo e = new EstoqueArquivo(pasta.resolve("estoque.csv"), pasta.resolve("movimentacoes.txt"));
            lanca(EstoqueException.class, () -> e.consultarQuantidade("P001"));
        });

        caso("CT-R-05", "consultar código na 2ª linha", pasta -> {
            igual(5, estoque(pasta, "P001;10", "P002;5").consultarQuantidade("P002"));
        });

        caso("CT-R-06", "linha sem ';' lança EstoqueException citando a linha", pasta -> {
            EstoqueArquivo e = estoque(pasta, "P001");
            String msg = lanca(EstoqueException.class, () -> e.consultarQuantidade("P001"));
            verdade(msg.contains("Linha 1"), "mensagem deveria citar a linha: " + msg);
        });

        caso("CT-R-07", "quantidade não numérica lança EstoqueException", pasta -> {
            EstoqueArquivo e = estoque(pasta, "P001;abc");
            lanca(EstoqueException.class, () -> e.consultarQuantidade("P001"));
        });

        caso("CT-R-08", "saída válida baixa o saldo e grava o log", pasta -> {
            EstoqueArquivo e = estoque(pasta, "P001;10", "P002;5");
            igual(true, e.registrarSaida("P001", 3));
            igual(7, e.consultarQuantidade("P001"));
            igual(5, e.consultarQuantidade("P002"));
            igual("P001;3\n", ler(pasta.resolve("movimentacoes.txt")));
            igual("P001", e.getUltimaMovimentacao());
        });

        caso("CT-R-09", "saída maior que o saldo retorna false e não altera nada", pasta -> {
            EstoqueArquivo e = estoque(pasta, "P001;10");
            igual(false, e.registrarSaida("P001", 11));
            igual(10, e.consultarQuantidade("P001"));
            igual(false, Files.exists(pasta.resolve("movimentacoes.txt")));
            igual("", e.getUltimaMovimentacao());
        });

        caso("CT-R-10", "saída exatamente igual ao saldo zera o produto", pasta -> {
            EstoqueArquivo e = estoque(pasta, "P001;10");
            igual(true, e.registrarSaida("P001", 10));
            igual(0, e.consultarQuantidade("P001"));
        });

        caso("CT-R-11", "quantidade negativa lança IllegalArgumentException", pasta -> {
            EstoqueArquivo e = estoque(pasta, "P001;10");
            lanca(IllegalArgumentException.class, () -> e.registrarSaida("P001", -5));
            igual(10, e.consultarQuantidade("P001"));
        });

        caso("CT-R-12", "quantidade zero lança IllegalArgumentException", pasta -> {
            EstoqueArquivo e = estoque(pasta, "P001;10");
            lanca(IllegalArgumentException.class, () -> e.registrarSaida("P999", 0));
        });

        caso("CT-R-13", "código nulo lança IllegalArgumentException", pasta -> {
            EstoqueArquivo e = estoque(pasta, "P001;10");
            lanca(IllegalArgumentException.class, () -> e.registrarSaida(null, 1));
            lanca(IllegalArgumentException.class, () -> e.consultarQuantidade(null));
        });

        caso("CT-R-14", "duas saídas de 10 com saldo 10: a 2ª retorna false", pasta -> {
            EstoqueArquivo e = estoque(pasta, "P001;10");
            igual(true, e.registrarSaida("P001", 10));
            igual(false, e.registrarSaida("P001", 10));
            igual("P001;10\n", ler(pasta.resolve("movimentacoes.txt")));
        });

        caso("CT-R-15", "movimentacoes.txt inacessível: lança erro e restaura o saldo", pasta -> {
            EstoqueArquivo e = estoque(pasta, "P001;10");
            Files.createDirectory(pasta.resolve("movimentacoes.txt"));
            lanca(EstoqueException.class, () -> e.registrarSaida("P001", 1));
            igual(10, e.consultarQuantidade("P001"));
        });

        caso("CT-R-16", "código com ';' ou quebra de linha é rejeitado", pasta -> {
            EstoqueArquivo e = estoque(pasta, "P001;10");
            lanca(IllegalArgumentException.class, () -> e.registrarSaida("P001;999", 1));
            lanca(IllegalArgumentException.class, () -> e.registrarSaida("P001\nP002", 1));
        });

        caso("CT-R-17", "falha durante a leitura (readLine) vira EstoqueException", pasta -> {
            estoque(pasta, "P001;10");
            EstoqueArquivo e = new EstoqueArquivo(pasta.resolve("estoque.csv"), pasta.resolve("movimentacoes.txt")) {
                @Override
                protected Reader abrirLeitor() {
                    return new Reader() {
                        public int read(char[] b, int o, int t) throws IOException {
                            throw new IOException("disco removido durante a leitura");
                        }
                        public void close() {
                        }
                    };
                }
            };
            lanca(EstoqueException.class, () -> e.consultarQuantidade("P001"));
        });

        caso("CT-R-18", "falha durante o write do log: lança erro e restaura o saldo", pasta -> {
            estoque(pasta, "P001;10");
            EstoqueArquivo e = new EstoqueArquivo(pasta.resolve("estoque.csv"), pasta.resolve("movimentacoes.txt")) {
                @Override
                protected Writer abrirEscritor() {
                    return new Writer() {
                        public void write(char[] b, int o, int t) throws IOException {
                            throw new IOException("sem espaço em disco");
                        }
                        public void flush() {
                        }
                        public void close() {
                        }
                    };
                }
            };
            lanca(EstoqueException.class, () -> e.registrarSaida("P001", 4));
            igual(10, e.consultarQuantidade("P001"));
            igual("", e.getUltimaMovimentacao());
        });

        caso("CT-R-19", "espaços em volta dos campos são aceitos", pasta -> {
            igual(10, estoque(pasta, " P001 ; 10 ").consultarQuantidade("P001"));
        });

        caso("CT-R-20", "quantidade negativa no arquivo lança EstoqueException", pasta -> {
            EstoqueArquivo e = estoque(pasta, "P001;-3");
            lanca(EstoqueException.class, () -> e.consultarQuantidade("P001"));
        });

        caso("CT-R-21", "linhas em branco no meio do arquivo são ignoradas", pasta -> {
            EstoqueArquivo e = estoque(pasta, "P001;10", "", "P002;5");
            igual(5, e.consultarQuantidade("P002"));
            igual(true, e.registrarSaida("P002", 2));
            igual(3, e.consultarQuantidade("P002"));
        });

        caso("CT-R-22", "10 threads tirando 1 de um saldo 5: só 5 conseguem", pasta -> {
            EstoqueArquivo e = estoque(pasta, "P001;5");
            AtomicInteger sucessos = new AtomicInteger();
            CountDownLatch largada = new CountDownLatch(1);
            List<Thread> threads = new ArrayList<>();
            for (int i = 0; i < 10; i++) {
                Thread t = new Thread(() -> {
                    try {
                        largada.await();
                        if (e.registrarSaida("P001", 1)) {
                            sucessos.incrementAndGet();
                        }
                    } catch (InterruptedException ex) {
                        Thread.currentThread().interrupt();
                    }
                });
                threads.add(t);
                t.start();
            }
            largada.countDown();
            for (Thread t : threads) {
                t.join();
            }
            igual(5, sucessos.get());
            igual(0, e.consultarQuantidade("P001"));
            igual(5L, (long) Files.readAllLines(pasta.resolve("movimentacoes.txt")).size());
        });

        System.out.println();
        System.out.println("Resumo REVISADO: " + passou + " passaram, " + falhas.size() + " falharam " + falhas);
        if (!falhas.isEmpty()) {
            System.exit(1);
        }
    }

    private static void caso(String id, String descricao, Caso caso) throws Exception {
        Path pasta = Files.createTempDirectory("revisado-" + id + "-");
        try {
            caso.executar(pasta);
            passou++;
            System.out.println("[PASSOU] " + id + " - " + descricao);
        } catch (AssertionError e) {
            falhas.add(id);
            System.out.println("[FALHOU] " + id + " - " + descricao);
            System.out.println("         " + e.getMessage());
        } finally {
            apagar(pasta);
        }
    }

    private static EstoqueArquivo estoque(Path pasta, String... linhas) throws IOException {
        Files.write(pasta.resolve("estoque.csv"), List.of(linhas), StandardCharsets.UTF_8);
        return new EstoqueArquivo(pasta.resolve("estoque.csv"), pasta.resolve("movimentacoes.txt"));
    }

    private static void igual(Object esperado, Object obtido) {
        if (!esperado.equals(obtido)) {
            throw new AssertionError("esperado " + esperado + "; obtido " + obtido);
        }
    }

    private static void verdade(boolean condicao, String mensagem) {
        if (!condicao) {
            throw new AssertionError(mensagem);
        }
    }

    private static String lanca(Class<? extends Throwable> tipo, Runnable acao) {
        try {
            acao.run();
        } catch (Throwable t) {
            if (tipo.isInstance(t)) {
                System.out.println("         (" + t.getClass().getSimpleName() + ": " + t.getMessage().replace("\n", "\\n") + ")");
                return t.getMessage();
            }
            throw new AssertionError("esperado " + tipo.getSimpleName() + "; obtido " + t);
        }
        throw new AssertionError("esperado " + tipo.getSimpleName() + "; nada foi lançado");
    }

    private static String ler(Path arquivo) throws IOException {
        return Files.exists(arquivo) ? Files.readString(arquivo, StandardCharsets.UTF_8) : "";
    }

    private static void apagar(Path pasta) throws IOException {
        try (Stream<Path> arquivos = Files.walk(pasta)) {
            for (Path p : arquivos.sorted(Comparator.reverseOrder()).toList()) {
                Files.deleteIfExists(p);
            }
        }
    }
}
