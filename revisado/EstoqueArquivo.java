import java.io.BufferedReader;
import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.regex.Pattern;

/**
 * Controle de estoque baseado em dois arquivos texto:
 * estoque.csv (codigo;quantidade) e movimentacoes.txt (log de saídas).
 */
public class EstoqueArquivo {

    private static final String SEPARADOR = ";";
    // só letras, números, hífen e underline: impede que o código quebre o CSV ou o log
    private static final Pattern CODIGO_VALIDO = Pattern.compile("[A-Za-z0-9_-]+");

    private final Path arquivoEstoque;
    private final Path arquivoMovimentacoes;
    private String ultimaMovimentacao = "";

    public EstoqueArquivo() {
        this(Paths.get("estoque.csv"), Paths.get("movimentacoes.txt"));
    }

    public EstoqueArquivo(Path arquivoEstoque, Path arquivoMovimentacoes) {
        this.arquivoEstoque = Objects.requireNonNull(arquivoEstoque, "arquivoEstoque");
        this.arquivoMovimentacoes = Objects.requireNonNull(arquivoMovimentacoes, "arquivoMovimentacoes");
    }

    /** Retorna o saldo do produto, ou 0 se ele não estiver cadastrado. */
    public synchronized int consultarQuantidade(String codigo) {
        validarCodigo(codigo);
        List<String> linhas = lerLinhas();
        for (int i = 0; i < linhas.size(); i++) {
            if (linhas.get(i).isBlank()) {
                continue;
            }
            String[] colunas = separar(linhas.get(i), i + 1);
            if (colunas[0].equals(codigo)) {
                return converterQuantidade(colunas[1], i + 1);
            }
        }
        return 0;
    }

    /**
     * Baixa a quantidade do estoque e grava a saída no log.
     * Retorna false apenas quando o saldo não é suficiente.
     * Entrada inválida gera IllegalArgumentException e falha de arquivo gera EstoqueException.
     */
    public synchronized boolean registrarSaida(String codigo, int quantidade) {
        validarCodigo(codigo);
        if (quantidade <= 0) {
            throw new IllegalArgumentException("A quantidade precisa ser maior que zero.");
        }
        int disponivel = consultarQuantidade(codigo);
        if (quantidade > disponivel) {
            return false;
        }

        List<String> estoqueAnterior = lerLinhas();
        gravarEstoque(atualizarSaldo(estoqueAnterior, codigo, disponivel - quantidade));

        try (Writer escrita = abrirEscritor()) {
            escrita.write(codigo + SEPARADOR + quantidade + "\n");
        } catch (IOException e) {
            // se o log não foi gravado, desfaz a baixa para os dois arquivos não divergirem
            gravarEstoque(estoqueAnterior);
            throw new EstoqueException("Não foi possível registrar a movimentação em "
                    + arquivoMovimentacoes + ". O saldo anterior foi restaurado.", e);
        }

        ultimaMovimentacao = codigo;
        return true;
    }

    public synchronized String getUltimaMovimentacao() {
        return ultimaMovimentacao;
    }

    // os dois métodos abaixo ficam protected para os testes poderem simular falhas de E/S
    protected Reader abrirLeitor() throws IOException {
        return Files.newBufferedReader(arquivoEstoque, StandardCharsets.UTF_8);
    }

    protected Writer abrirEscritor() throws IOException {
        return Files.newBufferedWriter(arquivoMovimentacoes, StandardCharsets.UTF_8,
                StandardOpenOption.CREATE, StandardOpenOption.APPEND);
    }

    private List<String> lerLinhas() {
        List<String> linhas = new ArrayList<>();
        try (BufferedReader leitor = new BufferedReader(abrirLeitor())) {
            String linha;
            while ((linha = leitor.readLine()) != null) {
                linhas.add(linha);
            }
        } catch (IOException e) {
            throw new EstoqueException("Não foi possível ler o arquivo de estoque " + arquivoEstoque, e);
        }
        return linhas;
    }

    private void gravarEstoque(List<String> linhas) {
        Path temporario = null;
        try {
            Path pasta = arquivoEstoque.toAbsolutePath().getParent();
            temporario = Files.createTempFile(pasta, "estoque", ".tmp");
            Files.write(temporario, linhas, StandardCharsets.UTF_8);
            // grava num temporário e troca de uma vez, assim o csv nunca fica pela metade
            Files.move(temporario, arquivoEstoque,
                    StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException e) {
            if (temporario != null) {
                try {
                    Files.deleteIfExists(temporario);
                } catch (IOException erroAoApagar) {
                    e.addSuppressed(erroAoApagar);
                }
            }
            throw new EstoqueException("Não foi possível atualizar o arquivo de estoque " + arquivoEstoque, e);
        }
    }

    private List<String> atualizarSaldo(List<String> linhas, String codigo, int novoSaldo) {
        List<String> atualizadas = new ArrayList<>(linhas.size());
        boolean alterou = false;
        for (int i = 0; i < linhas.size(); i++) {
            String linha = linhas.get(i);
            if (!alterou && !linha.isBlank() && separar(linha, i + 1)[0].equals(codigo)) {
                atualizadas.add(codigo + SEPARADOR + novoSaldo);
                alterou = true;
            } else {
                atualizadas.add(linha);
            }
        }
        return atualizadas;
    }

    private static String[] separar(String linha, int numeroLinha) {
        String[] colunas = linha.split(SEPARADOR, -1);
        if (colunas.length != 2) {
            throw new EstoqueException("Linha " + numeroLinha + " do estoque está mal formatada: \"" + linha + "\"");
        }
        colunas[0] = colunas[0].trim();
        colunas[1] = colunas[1].trim();
        return colunas;
    }

    private static int converterQuantidade(String valor, int numeroLinha) {
        int quantidade;
        try {
            quantidade = Integer.parseInt(valor);
        } catch (NumberFormatException e) {
            throw new EstoqueException("Quantidade inválida na linha " + numeroLinha + ": \"" + valor + "\"", e);
        }
        if (quantidade < 0) {
            throw new EstoqueException("Quantidade negativa na linha " + numeroLinha + ": " + quantidade);
        }
        return quantidade;
    }

    private static void validarCodigo(String codigo) {
        if (codigo == null || !CODIGO_VALIDO.matcher(codigo).matches()) {
            throw new IllegalArgumentException("Código de produto inválido: " + codigo);
        }
    }
}
