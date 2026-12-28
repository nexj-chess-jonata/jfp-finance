package com.jfpfinance.engine

import com.jfpfinance.core.Money
import com.jfpfinance.core.model.Cartao
import com.jfpfinance.core.model.Categoria
import com.jfpfinance.core.model.Conta
import com.jfpfinance.core.model.Operacao
import com.jfpfinance.core.model.TipoConta
import com.jfpfinance.core.model.TipoOperacao
import com.jfpfinance.core.repository.OperacaoRepository
import java.time.LocalDate
import java.time.YearMonth
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class ExclusoesEBalancoTest {

    private val corrente = Conta(id = 1, nome = "Inter", tipo = TipoConta.CONTA_BANCARIA, saldoInicial = Money.ZERO)
    private val cartao = Cartao(id = 10, nome = "Inter · Mastercard", limite = Money(500_000), diaFechamento = 25, diaVencimento = 5)

    private fun reais(valor: Long) = Money(valor * 100)
    private fun data(mes: Int, dia: Int) = LocalDate.of(2026, mes, dia)

    private class Repositorio : OperacaoRepository {
        val dados = LinkedHashMap<String, Operacao>()
        private val fluxo = MutableStateFlow<List<Operacao>>(emptyList())
        override fun observarTodas(): Flow<List<Operacao>> = fluxo
        override suspend fun listarTodas(): List<Operacao> = dados.values.toList()
        override suspend fun gravar(operacoes: List<Operacao>) {
            operacoes.forEach { dados[it.id] = it }
            fluxo.value = dados.values.toList()
        }
        override suspend fun excluir(ids: List<String>) {
            ids.forEach { dados.remove(it) }
            fluxo.value = dados.values.toList()
        }
        override suspend fun excluirTodas() {
            dados.clear()
            fluxo.value = emptyList()
        }
    }

    private fun gestao(repositorio: Repositorio): GestaoFinanceira {
        var n = 0
        return GestaoFinanceira(repositorio, gerarId = { "gen-${++n}" }, agora = { 1_000L })
    }

    private fun receita(id: String, valor: Long, quando: LocalDate = data(11, 3)) = Operacao(
        id = id, tipo = TipoOperacao.RECEITA, data = quando, valor = reais(valor), contaId = 1, criadaEm = 1
    )

    private fun compra(id: String, valor: Long, quando: LocalDate) = Operacao(
        id = id, tipo = TipoOperacao.COMPRA_CARTAO, data = quando, valor = reais(valor), cartaoId = 10, criadaEm = 1
    )

    // ---------- Excluir ----------

    @Test
    fun excluirApagaDeVezOLancamentoEOsSaldosVoltam() = runBlocking {
        val repo = Repositorio()
        val g = gestao(repo)
        g.registrar(receita("r1", 2000))
        g.registrar(compra("c1", 65, data(11, 1)))
        assertEquals(2, repo.dados.size)

        assertEquals(1, g.excluir("c1"))
        assertEquals(listOf("r1"), repo.dados.keys.toList())
        assertEquals(reais(2000), CalculadoraDeSaldos.saldoAtual(corrente, repo.dados.values, data(11, 30)))
        assertEquals(Money.ZERO, CalculadoraDeSaldos.dividaDoCartao(10, repo.dados.values, data(11, 30)))
    }

    @Test
    fun excluirUmLancamentoEstornadoLevaOEstornoJunto() = runBlocking {
        val repo = Repositorio()
        val g = gestao(repo)
        g.registrar(receita("r1", 500))
        g.estornar("r1", data(11, 4))
        assertEquals(2, repo.dados.size)

        assertEquals(2, g.excluir("r1"))
        assertTrue(repo.dados.isEmpty())
    }

    @Test
    fun excluirOEstornoTambemLevaOOriginal() = runBlocking {
        val repo = Repositorio()
        val g = gestao(repo)
        g.registrar(receita("r1", 500))
        g.estornar("r1", data(11, 4))
        val estorno = repo.dados.values.first { it.ehReversao }

        assertEquals(2, g.excluir(estorno.id))
        assertTrue(repo.dados.isEmpty())
    }

    @Test
    fun excluirCompraParceladaInteiraApagaTodasAsParcelas() = runBlocking {
        val repo = Repositorio()
        val g = gestao(repo)
        g.registrarParcelado(compra("modelo", 500, data(11, 10)), 5)
        assertEquals(5, repo.dados.size)
        val grupo = repo.dados.values.first().grupoId!!

        assertEquals(5, g.excluirGrupo(grupo))
        assertTrue(repo.dados.isEmpty())
        assertEquals(Money.ZERO, Faturas.limiteUtilizado(cartao, repo.dados.values))
    }

    @Test
    fun excluirSoUmaParcelaDeixaAsOutras() = runBlocking {
        val repo = Repositorio()
        val g = gestao(repo)
        g.registrarParcelado(compra("modelo", 500, data(11, 10)), 5)
        val segunda = repo.dados.values.first { it.parcela == 2 }

        assertEquals(1, g.excluir(segunda.id))
        assertEquals(4, repo.dados.size)
        assertEquals(reais(400), Faturas.limiteUtilizado(cartao, repo.dados.values))
    }

    @Test
    fun excluirLancamentoInexistenteNaoApagaNada() {
        val repo = Repositorio()
        val g = gestao(repo)
        runBlocking { g.registrar(receita("r1", 100)) }
        assertThrows(RegraFinanceiraException::class.java) { runBlocking { g.excluir("nao-existe") } }
        assertEquals(1, repo.dados.size)
    }

    @Test
    fun excluirTodosZeraOsLancamentos() = runBlocking {
        val repo = Repositorio()
        val g = gestao(repo)
        g.registrar(receita("r1", 100))
        g.registrar(compra("c1", 50, data(11, 2)))
        g.excluirTodos()
        assertTrue(repo.dados.isEmpty())
        assertEquals(Money.ZERO, CalculadoraDeSaldos.saldoTotal(listOf(corrente), repo.dados.values, data(11, 30)))
    }

    // ---------- Balanço ----------

    @Test
    fun balancoDoExemploDaPlanilha_entrou2000_aPagar700_saldoLivre1300() {
        val operacoes = listOf(
            receita("sal", 2000, data(11, 3)),
            compra("c1", 65, data(11, 1)),
            compra("c2", 635, data(11, 2))
        )
        val b = Balanco.calcular(listOf(corrente), listOf(cartao), operacoes, data(11, 20), YearMonth.of(2026, 11))
        assertEquals(reais(2000), b.entrou)
        assertEquals(reais(700), b.gastou)
        assertEquals(reais(2000), b.saldoNasContas)
        assertEquals(reais(700), b.aPagarNosCartoes)
        assertEquals(reais(1300), b.saldoLivre)
        assertEquals(reais(1300), b.resultadoDoMes)
    }

    @Test
    fun pagarAFaturaNaoMudaOSaldoLivre() {
        val antes = listOf(receita("sal", 2000), compra("c1", 700, data(11, 1)))
        val pagamento = Operacao(
            id = "p1", tipo = TipoOperacao.PAGAMENTO_FATURA, data = data(11, 10), valor = reais(700),
            contaId = 1, cartaoId = 10, criadaEm = 1
        )
        val mes = YearMonth.of(2026, 11)
        val a = Balanco.calcular(listOf(corrente), listOf(cartao), antes, data(11, 20), mes)
        val d = Balanco.calcular(listOf(corrente), listOf(cartao), antes + pagamento, data(11, 20), mes)
        assertEquals(reais(1300), a.saldoLivre)
        assertEquals(reais(1300), d.saldoLivre)
        assertEquals(Money.ZERO, d.aPagarNosCartoes)
        assertEquals(reais(700), d.gastou) // pagar a fatura não é uma nova despesa
    }

    @Test
    fun parcelasFuturasFicamSeparadasDoQueJaEstaParaPagar() = runBlocking {
        val repo = Repositorio()
        val g = gestao(repo)
        g.registrarParcelado(compra("modelo", 500, data(11, 10)), 5)
        val b = Balanco.calcular(listOf(corrente), listOf(cartao), repo.dados.values.toList(), data(11, 20), YearMonth.of(2026, 11))
        assertEquals(reais(100), b.aPagarNosCartoes)
        assertEquals(reais(400), b.parcelasFuturas)
        assertEquals(reais(100), b.porCartao.single().aPagarHoje)
        assertEquals(reais(400), b.porCartao.single().parcelasFuturas)
    }

    @Test
    fun guardarParaInvestimentoTiraDoSaldoELiveNaoViraDespesa() {
        val aplicacao = Operacao(
            id = "a1", tipo = TipoOperacao.APLICACAO, data = data(11, 5), valor = reais(500), contaId = 1, criadaEm = 1
        )
        val b = Balanco.calcular(
            listOf(corrente), listOf(cartao), listOf(receita("sal", 2000), aplicacao),
            data(11, 20), YearMonth.of(2026, 11)
        )
        assertEquals(reais(1500), b.saldoNasContas)
        assertEquals(reais(500), b.guardadoEmInvestimentos)
        assertEquals(Money.ZERO, b.gastou)
        assertEquals(reais(1500), b.saldoLivre)
    }
}
