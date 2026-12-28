package com.jfpfinance.engine

import com.jfpfinance.core.model.Operacao

/**
 * Regras para apagar lançamentos de vez.
 *
 * Diferente do estorno (que mantém o histórico), excluir remove o lançamento como se nunca tivesse existido.
 * Um lançamento e o estorno dele andam juntos: apagar só um dos dois deixaria o livro desencontrado
 * (o estorno sem original, ou o original voltando a valer sem o usuário ter pedido).
 */
object Exclusoes {

    /**
     * Identificadores que saem do livro ao excluir [id]: o próprio lançamento, o estorno dele
     * (ou o original, se [id] for um estorno).
     */
    fun alvosDeUm(operacoes: Collection<Operacao>, id: String): List<String> {
        val alvo = operacoes.firstOrNull { it.id == id }
            ?: throw RegraFinanceiraException("Lançamento $id não encontrado.")
        val ids = LinkedHashSet<String>()
        ids += alvo.id
        alvo.reverteId?.let { ids += it }
        operacoes.filter { it.reverteId == alvo.id }.forEach { ids += it.id }
        return ids.toList()
    }

    /** Tudo o que sai ao excluir uma compra parcelada (ou uma repetição mensal) inteira, com seus estornos. */
    fun alvosDoGrupo(operacoes: Collection<Operacao>, grupoId: String): List<String> {
        val doGrupo = operacoes.filter { it.grupoId == grupoId }
        if (doGrupo.isEmpty()) throw RegraFinanceiraException("Nenhum lançamento encontrado neste grupo.")
        val ids = LinkedHashSet<String>()
        doGrupo.forEach { ids += alvosDeUm(operacoes, it.id) }
        return ids.toList()
    }

    /** Confere que o livro que sobra continua coerente. Lança exceção se algum lançamento ficar órfão. */
    fun conferirRestante(operacoes: Collection<Operacao>, apagar: Set<String>) {
        LivroFinanceiro.de(operacoes.filter { it.id !in apagar })
    }
}
