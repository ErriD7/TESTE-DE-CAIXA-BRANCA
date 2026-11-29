import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;

public class TesteOriginal {

    interface Caso {
        String executar(Path pasta) throws Exception;
    }

    private static final String CLASSPATH = System.getProperty("cp.original");
    private static int passou = 0;
    private static final List<String> falhas = new ArrayList<>();

    public static void main(String[] args) throws Exception {
        System.out.println("=== Testes contra o código ORIGINAL ===");

        caso("CT-O-01", "consultar código na 1ª linha (caminho C3)", pasta -> {
            estoque(pasta, "P001;10", "P002;5");
            return esperar("RESULTADO=10", rodar(pasta, "consultar", "P001"));
        });

        caso("CT-O-02", "consultar código inexistente (caminho C4)", pasta -> {
            estoque(pasta, "P001;10");
            return esperar("RESULTADO=0", rodar(pasta, "consultar", "P999"));
        });

        caso("CT-O-03", "consultar com estoque.csv vazio (caminho C2)", pasta -> {
            estoque(pasta);
            return esperar("RESULTADO=0", rodar(pasta, "consultar", "P001"));
        });

        caso("CT-O-04", "estoque.csv inexistente deve sinalizar erro (caminho C1)", pasta ->
            esperarExcecao(rodar(pasta, "consultar", "P001")));

        caso("CT-O-05", "consultar código na 2ª linha (laço com 2 iterações)", pasta -> {
            estoque(pasta, "P001;10", "P002;5");
            return esperar("RESULTADO=5", rodar(pasta, "consultar", "P002"));
        });

        caso("CT-O-06", "linha sem ';' deve gerar erro de dados claro", pasta -> {
            estoque(pasta, "P001");
            return esperar("erro de dados tratado", rodar(pasta, "consultar", "P001"));
        });

        caso("CT-O-07", "quantidade não numérica deve gerar erro de dados claro", pasta -> {
            estoque(pasta, "P001;abc");
            return esperar("erro de dados tratado", rodar(pasta, "consultar", "P001"));
        });

        caso("CT-O-08", "saída válida grava log e baixa o saldo (caminho R2)", pasta -> {
            estoque(pasta, "P001;10");
            String r = rodar(pasta, "registrar", "P001", "3");
            String log = ler(pasta.resolve("movimentacoes.txt"));
            String saldo = rodar(pasta, "consultar", "P001");
            String obtido = r + " | log=[" + log.trim() + "] | depois: " + saldo;
            return r.equals("RESULTADO=true") && log.equals("P001;3\n") && saldo.equals("RESULTADO=7")
                    ? null : "esperado true, log=[P001;3] e saldo 7; obtido " + obtido;
        });

        caso("CT-O-09", "saída maior que o saldo retorna false (caminho R1)", pasta -> {
            estoque(pasta, "P001;10");
            return esperar("RESULTADO=false", rodar(pasta, "registrar", "P001", "11"));
        });

        caso("CT-O-10", "saída exatamente igual ao saldo (limite)", pasta -> {
            estoque(pasta, "P001;10");
            return esperar("RESULTADO=true", rodar(pasta, "registrar", "P001", "10"));
        });

        caso("CT-O-11", "quantidade negativa deve ser rejeitada", pasta -> {
            estoque(pasta, "P001;10");
            return esperarExcecao(rodar(pasta, "registrar", "P001", "-5"));
        });

        caso("CT-O-12", "quantidade zero de produto inexistente deve ser rejeitada", pasta -> {
            estoque(pasta, "P001;10");
            return esperarExcecao(rodar(pasta, "registrar", "P999", "0"));
        });

        caso("CT-O-13", "código nulo deve ser rejeitado", pasta -> {
            estoque(pasta, "P001;10");
            return esperarExcecao(rodar(pasta, "registrar", "<null>", "0"));
        });

        caso("CT-O-14", "duas saídas de 10 com saldo 10: a 2ª deve falhar", pasta -> {
            estoque(pasta, "P001;10");
            String primeira = rodar(pasta, "registrar", "P001", "10");
            String segunda = rodar(pasta, "registrar", "P001", "10");
            return primeira.equals("RESULTADO=true") && segunda.equals("RESULTADO=false")
                    ? null : "esperado true depois false; obtido " + primeira + " depois " + segunda;
        });

        caso("CT-O-15", "falha ao abrir movimentacoes.txt deve sinalizar erro (caminho R3)", pasta -> {
            estoque(pasta, "P001;10");
            Files.createDirectory(pasta.resolve("movimentacoes.txt"));
            return esperarExcecao(rodar(pasta, "registrar", "P001", "1"));
        });

        System.out.println();
        System.out.println("Resumo ORIGINAL: " + passou + " passaram, " + falhas.size() + " falharam " + falhas);
    }

    private static void caso(String id, String descricao, Caso caso) throws Exception {
        Path pasta = Files.createTempDirectory("original-" + id + "-");
        try {
            String erro = caso.executar(pasta);
            if (erro == null) {
                passou++;
                System.out.println("[PASSOU] " + id + " - " + descricao);
            } else {
                falhas.add(id);
                System.out.println("[FALHOU] " + id + " - " + descricao);
                System.out.println("         " + erro);
            }
        } finally {
            apagar(pasta);
        }
    }

    private static String esperar(String esperado, String obtido) {
        return esperado.equals(obtido) ? null : "esperado " + esperado + "; obtido " + obtido;
    }

    private static String esperarExcecao(String obtido) {
        return obtido.startsWith("EXCECAO=") ? null : "esperado erro sinalizado; obtido " + obtido;
    }

    private static String rodar(Path pasta, String... argumentos) throws IOException, InterruptedException {
        List<String> comando = new ArrayList<>(List.of("java", "-cp", CLASSPATH, "ExecutorOriginal"));
        comando.addAll(List.of(argumentos));
        Process processo = new ProcessBuilder(comando).directory(pasta.toFile())
                .redirectError(ProcessBuilder.Redirect.DISCARD).start();
        try (BufferedReader saida = new BufferedReader(
                new InputStreamReader(processo.getInputStream(), StandardCharsets.UTF_8))) {
            String linha = saida.readLine();
            processo.waitFor();
            return linha == null ? "(sem saída)" : linha;
        }
    }

    private static void estoque(Path pasta, String... linhas) throws IOException {
        Files.write(pasta.resolve("estoque.csv"), List.of(linhas), StandardCharsets.UTF_8);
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
