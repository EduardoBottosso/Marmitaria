// cliente/ClienteMarmitaria.java
// Cliente ICE do sistema de Marmitaria — Java
//
// Responsabilidades:
//   1. Conectar ao servidor ICE (CardapioDigital)
//   2. Montar um pedido com itens de tamanhos variados (P, M, G)
//   3. Enviar o pedido e exibir a resposta
//
// Dependências:
//   - zeroc-ice (via Maven ou Gradle — ver pom.xml)
//
// Geração dos stubs Java a partir do slice:
//   slice2java ../slice/marmitaria.ice
//
// Compilação:
//   javac -cp .:ice.jar ClienteMarmitaria.java Marmitaria/*.java
//
// Uso:
//   java -cp .:ice.jar ClienteMarmitaria [host] [porta]
//   java -cp .:ice.jar ClienteMarmitaria 127.0.0.1 10000

import Marmitaria.CardapioDigitalPrx;
import Marmitaria.ItemPedido;
import Marmitaria.TamanhoMarmita;

import com.zeroc.Ice.Communicator;
import com.zeroc.Ice.Util;
import com.zeroc.Ice.ObjectPrx;

import java.util.ArrayList;
import java.util.List;
import java.util.Scanner;

public class ClienteMarmitaria {

    public static void main(String[] args) {
        String host = args.length > 0 ? args[0] : "127.0.0.1";
        int porta = args.length > 1 ? Integer.parseInt(args[1]) : 10000;

        // Inicializa runtime ICE
        try (Communicator communicator = Util.initialize()) {

            // Proxy do servant CardapioDigital no servidor
            String proxy = String.format(
                "CardapioDigital:tcp -h %s -p %d", host, porta
            );
            ObjectPrx base = communicator.stringToProxy(proxy);
            CardapioDigitalPrx cardapio = CardapioDigitalPrx.checkedCast(base);

            if (cardapio == null) {
                System.err.println("[ERRO] Não foi possível conectar ao servidor em "
                        + host + ":" + porta);
                System.exit(1);
            }

            System.out.println("=== Marmitaria Digital ===");
            System.out.println("Conectado ao servidor " + host + ":" + porta);
            System.out.println();

            // Monta pedido interativamente
            List<ItemPedido> itens = montarPedidoInterativo();

            if (itens.isEmpty()) {
                System.out.println("Nenhum item informado. Pedido cancelado.");
                return;
            }

            // Exibe resumo antes de enviar
            System.out.println("\n--- Resumo do pedido ---");
            for (ItemPedido item : itens) {
                System.out.printf("  %dx Marmita %s%n",
                        item.quantidade, tamanhoParaString(item.tamanho));
            }
            System.out.println("------------------------");

            // Envia pedido ao servidor (chamada síncrona bloqueante)
            System.out.println("\nEnviando pedido...");
            String resposta = cardapio.fazerPedido(
                    itens.toArray(new ItemPedido[0])
            );

            System.out.println("Resposta do servidor: " + resposta);

        } catch (com.zeroc.Ice.LocalException e) {
            System.err.println("[ERRO ICE] " + e.getMessage());
            System.exit(1);
        }
    }

    /**
     * Coleta os itens do pedido via terminal.
     * O cliente informa quantas marmitas de cada tamanho deseja.
     */
    private static List<ItemPedido> montarPedidoInterativo() {
        Scanner scanner = new Scanner(System.in);
        List<ItemPedido> itens = new ArrayList<>();

        System.out.println("Informe a quantidade de marmitas por tamanho.");
        System.out.println("(Digite 0 para não pedir aquele tamanho)\n");

        TamanhoMarmita[] tamanhos = {
            TamanhoMarmita.P,
            TamanhoMarmita.M,
            TamanhoMarmita.G
        };

        for (TamanhoMarmita tamanho : tamanhos) {
            String label = tamanhoParaString(tamanho);
            int qtd = lerInteiro(scanner,
                    "Marmita " + label + " (insumos x" + fatorInsumo(tamanho)
                    + " + embalagem " + label + "): ");

            if (qtd > 0) {
                ItemPedido item = new ItemPedido();
                item.tamanho = tamanho;
                item.quantidade = qtd;
                itens.add(item);
            }
        }

        return itens;
    }

    private static int lerInteiro(Scanner scanner, String prompt) {
        while (true) {
            System.out.print(prompt);
            try {
                String linha = scanner.nextLine().trim();
                int valor = Integer.parseInt(linha);
                if (valor < 0) {
                    System.out.println("  Valor inválido. Digite 0 ou mais.");
                    continue;
                }
                return valor;
            } catch (NumberFormatException e) {
                System.out.println("  Entrada inválida. Digite um número inteiro.");
            }
        }
    }

    private static String tamanhoParaString(TamanhoMarmita tamanho) {
        switch (tamanho) {
            case P: return "P";
            case M: return "M";
            case G: return "G";
            default: return "?";
        }
    }

    /** Insumos por marmita: P=1, M=2, G=3 */
    private static int fatorInsumo(TamanhoMarmita tamanho) {
        switch (tamanho) {
            case P: return 1;
            case M: return 2;
            case G: return 3;
            default: return 0;
        }
    }
}
