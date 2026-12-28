package com.jfpfinance.engine

import com.jfpfinance.core.Money
import com.jfpfinance.core.model.Cartao
import com.jfpfinance.core.model.Conta
import com.jfpfinance.core.model.Operacao
import com.jfpfinance.core.model.SituacaoOperacao
import com.jfpfinance.core.model.TipoOperacao
import com.jfpfinance.core.somar
import java.time.LocalDate
import java.time.YearMonth

/** O que falta pagar de um cartão. Só compras já confirmadas entram. */
data class BalancoDoCartao(
    val cartao: Cartao,
    /** Compras feitas até hoje que ainda não foram pagas. */
    val aPagarHoje: Money,
    /** Parcelas de compras já feitas que só serão cobradas nas faturas dos próximos meses. */
    val parcelasFuturas: Money
)

/**
 * Balanço simples, na linguagem de quem usa: entrou, tem para pagar, sobrou.
 *
 * - [entrou] e [gastou] são do mês escolhido (só o que já aconteceu).
 * - [saldoNasContas], [aPagarNosCartoes] e [guardadoEmInvestimentos] são a posição de hoje.
 * - [saldoLivre] é o dinheiro das contas menos o que está para pagar nos cartões.
 *   Quando a fatura é paga, as contas e o "a pagar" caem juntos, então o saldo livre não muda.
 */
data class BalancoDoMes(
    val mes: YearMonth,
    val entrou: Money,
    val gastou: Money,
    val saldoNasContas: Money,
    val aPagarNosCartoes: Money,
    val parcelasFuturas: Money,
    val guardadoEmInvestimentos: Money,
    val porCartao: List<BalancoDoCartao>
) {
    val resultadoDoMes: Money get() = entrou - gastou
    val saldoLivre: Money get() = saldoNasContas - aPagarNosCartoes
}

object Balanco {

    fun calcular(
        contas: List<Conta>,
        cartoes: List<Cartao>,
        operacoes: List<Operacao>,
        hoje: LocalDate,
        mes: YearMonth
    ): BalancoDoMes {
        val resumo = ResumoFinanceiro.doPeriodo(operacoes, mes.atDay(1), mes.atEndOfMonth())
        val porCartao = cartoes.map { cartao ->
            val aPagar = CalculadoraDeSaldos.dividaDoCartao(cartao.id, operacoes, hoje)
            val utilizado = Faturas.limiteUtilizado(cartao, operacoes)
            BalancoDoCartao(cartao, aPagarHoje = aPagar, parcelasFuturas = utilizado - aPagar)
        }
        return BalancoDoMes(
            mes = mes,
            entrou = resumo.receitas,
            gastou = resumo.despesas,
            saldoNasContas = CalculadoraDeSaldos.saldoTotal(contas, operacoes, hoje),
            aPagarNosCartoes = porCartao.map { it.aPagarHoje }.somar(),
            parcelasFuturas = porCartao.map { it.parcelasFuturas }.somar(),
            guardadoEmInvestimentos = guardado(operacoes, hoje),
            porCartao = porCartao
        )
    }

    /** Aplicações menos resgates já confirmados. Um estorno inverte o sinal. */
    private fun guardado(operacoes: List<Operacao>, hoje: LocalDate): Money =
        operacoes
            .filter { it.situacao == SituacaoOperacao.CONFIRMADA && !it.data.isAfter(hoje) }
            .map { operacao ->
                val base = when (operacao.tipo) {
                    TipoOperacao.APLICACAO -> operacao.valor
                    TipoOperacao.RESGATE_INVESTIMENTO -> -operacao.valor
                    else -> Money.ZERO
                }
                if (operacao.ehReversao) -base else base
            }
            .somar()
}
