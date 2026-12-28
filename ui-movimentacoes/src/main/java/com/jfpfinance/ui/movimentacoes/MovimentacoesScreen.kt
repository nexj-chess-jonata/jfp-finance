package com.jfpfinance.ui.movimentacoes

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jfpfinance.core.Money
import com.jfpfinance.core.formatarBR
import com.jfpfinance.core.rotulo
import com.jfpfinance.core.model.Operacao
import com.jfpfinance.core.model.SituacaoOperacao
import com.jfpfinance.ui.comum.DialogoDeConfirmacao

private val ABAS = listOf("Balanço", "Lançamentos", "Pendentes", "Cartões")

@Composable
fun MovimentacoesScreen(
    viewModel: MovimentacoesViewModel,
    modifier: Modifier = Modifier,
    /** Abre a área Patrimônio, onde o aporte em investimento é registrado por completo. */
    aoGuardarInvestimento: () -> Unit = {}
) {
    val estado by viewModel.estado.collectAsStateWithLifecycle()
    var aba by rememberSaveable { mutableIntStateOf(0) }
    var mostrarNovoLancamento by remember { mutableStateOf(false) }
    var mostrarNovoCartao by remember { mutableStateOf(false) }
    var operacaoSelecionada by remember { mutableStateOf<Operacao?>(null) }
    var cartaoParaPagar by remember { mutableStateOf<ResumoCartao?>(null) }
    var pedidoDeExclusao by remember { mutableStateOf<Pair<Operacao, Boolean>?>(null) }
    var confirmarApagarTudo by remember { mutableStateOf(false) }

    Box(modifier = modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ABAS.forEachIndexed { indice, titulo ->
                    val conteudo: @Composable () -> Unit = {
                        Text(titulo, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelMedium)
                    }
                    if (aba == indice) {
                        Button(
                            onClick = {},
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(horizontal = 4.dp)
                        ) { conteudo() }
                    } else {
                        OutlinedButton(
                            onClick = { aba = indice },
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(horizontal = 4.dp)
                        ) { conteudo() }
                    }
                }
            }

            when (aba) {
                0 -> AbaBalanco(
                    estado = estado,
                    aoMesAnterior = viewModel::mesAnterior,
                    aoProximoMes = viewModel::proximoMes,
                    aoGuardarInvestimento = aoGuardarInvestimento,
                    aoApagarTudo = { confirmarApagarTudo = true }
                )
                1 -> AbaLancamentos(
                    estado = estado,
                    aoMesAnterior = viewModel::mesAnterior,
                    aoProximoMes = viewModel::proximoMes,
                    aoSelecionar = { operacaoSelecionada = it }
                )
                2 -> AbaPendentes(estado = estado, aoSelecionar = { operacaoSelecionada = it })
                else -> AbaCartoes(
                    estado = estado,
                    aoMesAnterior = viewModel::mesAnterior,
                    aoProximoMes = viewModel::proximoMes,
                    aoNovoCartao = { mostrarNovoCartao = true },
                    aoPagar = { cartaoParaPagar = it },
                    aoSelecionar = { operacaoSelecionada = it }
                )
            }
        }

        FloatingActionButton(
            onClick = { mostrarNovoLancamento = true },
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(16.dp)
        ) {
            Icon(Icons.Filled.Add, contentDescription = "Novo lançamento")
        }
    }

    if (mostrarNovoLancamento) {
        DialogoNovoLancamento(
            estado = estado,
            aoCancelar = { mostrarNovoLancamento = false },
            aoSalvar = { novo, lancarOutro ->
                viewModel.lancar(novo)
                if (!lancarOutro) mostrarNovoLancamento = false
            }
        )
    }

    if (mostrarNovoCartao) {
        DialogoNovoCartao(
            aoCancelar = { mostrarNovoCartao = false },
            aoSalvar = { nome, limite, fechamento, vencimento ->
                viewModel.salvarCartao(nome, limite, fechamento, vencimento)
                mostrarNovoCartao = false
            }
        )
    }

    cartaoParaPagar?.let { resumo ->
        DialogoPagarFatura(
            resumo = resumo,
            contas = estado.contas,
            aoCancelar = { cartaoParaPagar = null },
            aoPagar = { contaId, valor ->
                viewModel.pagarFatura(resumo.cartao.id, contaId, valor)
                cartaoParaPagar = null
            }
        )
    }

    operacaoSelecionada?.let { operacao ->
        DialogoAcoes(
            operacao = operacao,
            jaEstornada = operacao.id in estado.revertidas,
            aoFechar = { operacaoSelecionada = null },
            aoEstornar = {
                viewModel.estornar(operacao)
                operacaoSelecionada = null
            },
            aoConfirmar = {
                viewModel.confirmarHoje(operacao.id)
                operacaoSelecionada = null
            },
            aoCancelarPrevista = {
                viewModel.cancelarPrevista(operacao.id)
                operacaoSelecionada = null
            },
            tamanhoDoGrupo = operacao.grupoId?.let { estado.tamanhoDosGrupos[it] } ?: 1,
            aoPedirExclusao = { grupoInteiro ->
                pedidoDeExclusao = operacao to grupoInteiro
                operacaoSelecionada = null
            }
        )
    }

    pedidoDeExclusao?.let { (operacao, grupoInteiro) ->
        val total = operacao.grupoId?.let { estado.tamanhoDosGrupos[it] } ?: 1
        DialogoDeConfirmacao(
            titulo = if (grupoInteiro) "Excluir os $total lançamentos?" else "Excluir este lançamento?",
            mensagem = (
                if (grupoInteiro) "Todas as parcelas ou repetições deste lançamento serão apagadas. "
                else "\"${operacao.descricao.ifBlank { rotuloDoTipo(operacao.tipo) }}\" (${operacao.valor.formatarBRL()}) será apagado. "
                ) + "Isso não deixa histórico e não pode ser desfeito.",
            aoConfirmar = {
                val grupo = operacao.grupoId
                if (grupoInteiro && grupo != null) viewModel.excluirGrupo(grupo) else viewModel.excluir(operacao.id)
                pedidoDeExclusao = null
            },
            aoCancelar = { pedidoDeExclusao = null }
        )
    }

    if (confirmarApagarTudo) {
        DialogoDeConfirmacao(
            titulo = "Apagar todos os lançamentos?",
            mensagem = "Todas as receitas, despesas, compras no cartão, transferências e pagamentos serão apagados " +
                "e os números voltam a zero. Suas contas, cartões e categorias continuam cadastrados. " +
                "Isso não pode ser desfeito.",
            aoConfirmar = {
                viewModel.excluirTodos()
                confirmarApagarTudo = false
            },
            aoCancelar = { confirmarApagarTudo = false }
        )
    }

    estado.erro?.let { mensagem ->
        AlertDialog(
            onDismissRequest = viewModel::limparErro,
            title = { Text("Não foi possível concluir") },
            text = { Text(mensagem) },
            confirmButton = { TextButton(onClick = viewModel::limparErro) { Text("OK") } }
        )
    }
}

@Composable
private fun AbaLancamentos(
    estado: MovimentacoesUiState,
    aoMesAnterior: () -> Unit,
    aoProximoMes: () -> Unit,
    aoSelecionar: (Operacao) -> Unit
) {
    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 88.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item { NavegadorDeMes(estado, aoMesAnterior, aoProximoMes) }
        estado.resumoDoMes?.let { resumo ->
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        LinhaResumo("Receitas confirmadas", resumo.receitas)
                        LinhaResumo("Despesas confirmadas", resumo.despesas)
                        LinhaResumo("Resultado", resumo.resultado, destaque = true)
                    }
                }
            }
        }
        if (!estado.carregando && estado.lancamentosDoMes.isEmpty()) {
            item {
                Text(
                    "Nenhum lançamento neste mês. Toque em + para registrar.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        items(estado.lancamentosDoMes, key = { it.id }) { operacao ->
            LinhaOperacao(operacao, estado, aoSelecionar)
        }
    }
}

@Composable
private fun AbaPendentes(estado: MovimentacoesUiState, aoSelecionar: (Operacao) -> Unit) {
    val vencidos = estado.pendentes.filter { it.data.isBefore(estado.hoje) }
    val aVencer = estado.pendentes.filter { !it.data.isBefore(estado.hoje) }

    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 88.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (!estado.carregando && estado.pendentes.isEmpty()) {
            item {
                Text(
                    "Nenhuma conta a pagar ou a receber. Para criar uma, registre um lançamento " +
                        "e desmarque \"Já aconteceu\".",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        if (vencidos.isNotEmpty()) {
            item {
                Text(
                    "Vencidos",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.error
                )
            }
            items(vencidos, key = { "v-${it.id}" }) { LinhaOperacao(it, estado, aoSelecionar) }
        }
        if (aVencer.isNotEmpty()) {
            item { Text("A vencer", style = MaterialTheme.typography.titleMedium) }
            items(aVencer, key = { "a-${it.id}" }) { LinhaOperacao(it, estado, aoSelecionar) }
        }
    }
}

@Composable
private fun AbaCartoes(
    estado: MovimentacoesUiState,
    aoMesAnterior: () -> Unit,
    aoProximoMes: () -> Unit,
    aoNovoCartao: () -> Unit,
    aoPagar: (ResumoCartao) -> Unit,
    aoSelecionar: (Operacao) -> Unit
) {
    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 88.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item {
            OutlinedButton(onClick = aoNovoCartao) { Text("Novo cartão") }
        }
        item { NavegadorDeMes(estado, aoMesAnterior, aoProximoMes) }
        if (!estado.carregando && estado.cartoes.isEmpty()) {
            item {
                Text(
                    "Nenhum cartão cadastrado.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        items(estado.cartoes, key = { it.cartao.id }) { resumo ->
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(resumo.cartao.nome, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                    LinhaResumo("Limite", resumo.cartao.limite)
                    LinhaResumo("Tem para pagar (até hoje)", resumo.aPagarHoje, destaque = true)
                    LinhaResumo("Parcelas que ainda vão chegar", resumo.parcelasFuturas)
                    LinhaResumo("Em uso (soma das duas)", resumo.utilizado)
                    LinhaResumo("Disponível", resumo.disponivel)
                    Text(
                        "Fecha no dia ${resumo.cartao.diaFechamento} · vence no dia ${resumo.cartao.diaVencimento}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    val fatura = resumo.faturaAPagar
                    if (fatura == null) {
                        Text(
                            "Nenhuma fatura em aberto.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        val situacao = if (fatura.fechadaEm(estado.hoje)) "fechada" else "ainda aberta"
                        Text(
                            "Fatura com vencimento em ${fatura.vencimento.formatarBR()} ($situacao): " +
                                "falta pagar ${fatura.restante.formatarBRL()}",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Button(onClick = { aoPagar(resumo) }, enabled = estado.contas.isNotEmpty()) {
                            Text("Pagar fatura")
                        }
                    }
                    Text(
                        "Compras de ${estado.mes.rotulo()}",
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.padding(top = 8.dp)
                    )
                    if (resumo.comprasDoMes.isEmpty()) {
                        Text(
                            "Nenhuma compra neste mês. Toque em + e escolha \"Compra no cartão\".",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    resumo.comprasDoMes.forEach { compra ->
                        val parcela = if (compra.parcela != null && compra.totalParcelas != null) {
                            " · parcela ${compra.parcela}/${compra.totalParcelas}"
                        } else ""
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { aoSelecionar(compra) }
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "${compra.data.formatarBR()} · " +
                                    compra.descricao.ifBlank { "Compra" } + parcela,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.weight(1f),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(compra.valor.formatarBRL(), style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NavegadorDeMes(estado: MovimentacoesUiState, aoMesAnterior: () -> Unit, aoProximoMes: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        TextButton(onClick = aoMesAnterior) { Text("‹ Anterior") }
        Text(
            estado.mes.rotulo(),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.weight(1f),
            maxLines = 1
        )
        TextButton(onClick = aoProximoMes) { Text("Próximo ›") }
    }
}

/** Visão simples: o que entrou, o que está para pagar e o que sobra. */
@Composable
private fun AbaBalanco(
    estado: MovimentacoesUiState,
    aoMesAnterior: () -> Unit,
    aoProximoMes: () -> Unit,
    aoGuardarInvestimento: () -> Unit,
    aoApagarTudo: () -> Unit
) {
    val balanco = estado.balanco
    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 88.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item { NavegadorDeMes(estado, aoMesAnterior, aoProximoMes) }
        if (balanco != null) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("No mês", style = MaterialTheme.typography.titleSmall)
                        LinhaResumo("Entrou", balanco.entrou)
                        LinhaResumo("Gastou (conta e cartão)", balanco.gastou)
                        LinhaResumo("Entrou menos gastou", balanco.resultadoDoMes, destaque = true)
                    }
                }
            }
            item {
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Hoje", style = MaterialTheme.typography.titleSmall)
                        LinhaResumo("Dinheiro nas contas", balanco.saldoNasContas)
                        LinhaResumo("Tem para pagar nos cartões", balanco.aPagarNosCartoes)
                        LinhaResumo("Saldo (contas menos cartões)", balanco.saldoLivre, destaque = true)
                        LinhaResumo("Parcelas que ainda vão chegar", balanco.parcelasFuturas)
                        LinhaResumo("Guardado em investimentos", balanco.guardadoEmInvestimentos)
                        Text(
                            "O saldo já desconta o que está para pagar nos cartões. Parcelas futuras " +
                                "não entram nele.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            if (balanco.porCartao.isNotEmpty()) {
                item { Text("Por cartão", style = MaterialTheme.typography.titleSmall) }
                items(balanco.porCartao, key = { it.cartao.id }) { item ->
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(item.cartao.nome, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                            LinhaResumo("Tem para pagar", item.aPagarHoje)
                            LinhaResumo("Parcelas futuras", item.parcelasFuturas)
                        }
                    }
                }
            }
        }
        item {
            Button(onClick = aoGuardarInvestimento, modifier = Modifier.fillMaxWidth()) {
                Text("Guardar parte do saldo para investimento")
            }
        }
        item {
            Text(
                "O aporte é feito em Patrimônio › Investimentos › Aportar. Ele sai da conta e passa a " +
                    "contar como dinheiro guardado, não como gasto.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        item {
            OutlinedButton(onClick = aoApagarTudo, modifier = Modifier.fillMaxWidth()) {
                Text("Apagar todos os lançamentos", color = MaterialTheme.colorScheme.error)
            }
        }
    }
}

@Composable
private fun LinhaResumo(rotulo: String, valor: Money, destaque: Boolean = false) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            rotulo,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f)
        )
        Text(
            valor.formatarBRL(),
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = if (destaque) FontWeight.SemiBold else FontWeight.Normal,
            color = if (valor.isNegativo) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun LinhaOperacao(
    operacao: Operacao,
    estado: MovimentacoesUiState,
    aoSelecionar: (Operacao) -> Unit
) {
    val categoria = estado.categorias.firstOrNull { it.id == operacao.categoriaId }?.nome
    val conta = estado.contas.firstOrNull { it.id == operacao.contaId }?.nome
    val destino = estado.contas.firstOrNull { it.id == operacao.contaDestinoId }?.nome
    val cartao = estado.cartoes.firstOrNull { it.cartao.id == operacao.cartaoId }?.cartao?.nome

    val titulo = operacao.descricao.ifBlank { categoria ?: rotuloDoTipo(operacao.tipo) }
    val detalhes = buildList {
        add(operacao.data.formatarBR())
        if (conta != null && destino != null) add("$conta → $destino") else if (conta != null) add(conta)
        if (cartao != null) add(cartao)
        if (categoria != null && operacao.descricao.isNotBlank()) add(categoria)
        if (operacao.parcela != null && operacao.totalParcelas != null) {
            add("parcela ${operacao.parcela}/${operacao.totalParcelas}")
        }
        when {
            operacao.ehReversao -> add("estorno")
            operacao.id in estado.revertidas -> add("estornada")
            operacao.situacao == SituacaoOperacao.PREVISTA -> add("prevista")
        }
    }.joinToString(" · ")

    val sinal = sinalVisual(operacao)
    val prefixo = when {
        sinal > 0 -> "+ "
        sinal < 0 -> "- "
        else -> ""
    }
    val cor = when {
        operacao.situacao == SituacaoOperacao.PREVISTA -> MaterialTheme.colorScheme.onSurfaceVariant
        sinal > 0 -> MaterialTheme.colorScheme.primary
        sinal < 0 -> MaterialTheme.colorScheme.error
        else -> MaterialTheme.colorScheme.onSurface
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { aoSelecionar(operacao) }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(titulo, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    detalhes,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                prefixo + operacao.valor.formatarBRL(),
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                color = cor,
                modifier = Modifier.padding(start = 12.dp)
            )
        }
    }
}

@Composable
private fun DialogoAcoes(
    operacao: Operacao,
    jaEstornada: Boolean,
    aoFechar: () -> Unit,
    aoEstornar: () -> Unit,
    aoConfirmar: () -> Unit,
    aoCancelarPrevista: () -> Unit,
    tamanhoDoGrupo: Int,
    aoPedirExclusao: (grupoInteiro: Boolean) -> Unit
) {
    val podeEstornar = operacao.situacao == SituacaoOperacao.CONFIRMADA && !operacao.ehReversao && !jaEstornada

    AlertDialog(
        onDismissRequest = aoFechar,
        title = { Text(operacao.descricao.ifBlank { rotuloDoTipo(operacao.tipo) }) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("${rotuloDoTipo(operacao.tipo)} · ${operacao.data.formatarBR()} · ${operacao.valor.formatarBRL()}")
                when {
                    operacao.situacao == SituacaoOperacao.PREVISTA -> {
                        TextButton(onClick = aoConfirmar) { Text("Confirmar com a data de hoje") }
                        TextButton(onClick = aoCancelarPrevista) { Text("Cancelar esta previsão") }
                    }
                    podeEstornar -> {
                        Text(
                            "Lançamentos confirmados não são apagados. O estorno anula o efeito " +
                                "e os dois registros ficam no histórico.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        TextButton(onClick = aoEstornar) { Text("Estornar") }
                    }
                    operacao.ehReversao -> Text("Este registro é um estorno.", style = MaterialTheme.typography.bodySmall)
                    jaEstornada -> Text("Este lançamento já foi estornado.", style = MaterialTheme.typography.bodySmall)
                }
                TextButton(onClick = { aoPedirExclusao(false) }) {
                    Text("Excluir este lançamento", color = MaterialTheme.colorScheme.error)
                }
                if (operacao.grupoId != null && tamanhoDoGrupo > 1) {
                    TextButton(onClick = { aoPedirExclusao(true) }) {
                        Text("Excluir todos os $tamanhoDoGrupo (parcelas ou repetições)", color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = aoFechar) { Text("Fechar") } }
    )
}
