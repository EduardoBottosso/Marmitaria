// marmitaria.ice
// Interface ICE do sistema de marmitaria.
// Gerado para: servidor Python + cliente Java

module Marmitaria {

    enum TamanhoMarmita { P, M, G };

    struct ItemPedido {
        TamanhoMarmita tamanho;
        int quantidade;
    };

    sequence<ItemPedido> ListaItens;

    interface CardapioDigital {
        // Envia um pedido com uma lista de itens (tamanho + quantidade).
        // Retorna "Pedido recebido" ao cliente.
        string fazerPedido(ListaItens itens);
    };

};
