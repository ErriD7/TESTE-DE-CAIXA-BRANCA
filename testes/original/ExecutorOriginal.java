public class ExecutorOriginal {

    public static void main(String[] args) {
        EstoqueArquivo estoque = new EstoqueArquivo();
        String codigo = "<null>".equals(args[1]) ? null : args[1];
        try {
            if ("consultar".equals(args[0])) {
                System.out.println("RESULTADO=" + estoque.consultarQuantidade(codigo));
            } else {
                System.out.println("RESULTADO=" + estoque.registrarSaida(codigo, Integer.parseInt(args[2])));
            }
        } catch (RuntimeException e) {
            System.out.println("EXCECAO=" + e.getClass().getSimpleName());
        }
    }
}
