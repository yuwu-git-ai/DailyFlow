package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.AccountingAccountSummary
import com.example.data.model.AccountingCategories
import com.example.data.model.AccountingCategoryEntity
import com.example.data.model.AccountingLedgerCalculator
import com.example.data.model.AccountingRecord
import com.example.data.model.AccountingType
import com.example.data.model.BudgetStatus
import com.example.ui.components.AccountCalibrationDialog
import com.example.ui.components.CategoryBudgetDialog
import com.example.ui.theme.AmberTertiary
import com.example.ui.theme.IndigoPrimary
import com.example.ui.theme.TealSecondary
import com.example.ui.viewmodel.MainViewModel
import com.example.util.FileHelper
import java.util.Calendar
import java.util.Locale

private enum class AccountingFilterType(val label: String) {
    ALL("全部"),
    EXPENSE("支出"),
    INCOME("收入"),
    TRANSFER("转账")
}

@Composable
fun AccountingScreen(
    viewModel: MainViewModel,
    onAddNewRecord: () -> Unit,
    onEditRecord: (AccountingRecord) -> Unit,
    modifier: Modifier = Modifier
) {
    val allRecords by viewModel.allAccountingRecords.collectAsState()
    val allAccounts by viewModel.allAccountingAccounts.collectAsState()
    val allCategories by viewModel.allAccountingCategories.collectAsState()
    val allBudgets by viewModel.allAccountingBudgets.collectAsState()
    val isAssetHidden by viewModel.isAssetHidden.collectAsState()

    val todayCal = remember { Calendar.getInstance() }
    var selectedYear by remember { mutableStateOf(todayCal.get(Calendar.YEAR)) }
    var selectedMonth by remember { mutableStateOf(todayCal.get(Calendar.MONTH)) } // 0-based
    var filterType by remember { mutableStateOf(AccountingFilterType.ALL) }
    var selectedCategory by remember { mutableStateOf<String?>(null) }
    var showSearch by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }

    var showAccountDialog by remember { mutableStateOf(false) }
    var editingAccountSummary by remember { mutableStateOf<AccountingAccountSummary?>(null) }
    var showBudgetDialog by remember { mutableStateOf(false) }
    var pendingDeleteRecord by remember { mutableStateOf<AccountingRecord?>(null) }

    val monthPrefix = String.format(Locale.US, "%04d-%02d", selectedYear, selectedMonth + 1)
    val todayDateString = remember { FileHelper.getTodayDateString() }

    val effectiveAccounts = remember(allAccounts) {
        if (allAccounts.isNotEmpty()) allAccounts else AccountingCategories.defaultAccountEntities()
    }

    val accountSummaries = remember(effectiveAccounts, allRecords, monthPrefix) {
        AccountingLedgerCalculator.computeAccountSummaries(effectiveAccounts, allRecords, monthPrefix)
    }
    val totalAssetCents = remember(accountSummaries) {
        accountSummaries.sumOf { it.currentBalanceCents }
    }

    val monthRecords = remember(allRecords, monthPrefix) {
        allRecords.filter { it.dateString.startsWith(monthPrefix) }
    }

    val monthExpenseCents = remember(monthRecords) {
        monthRecords.filter { it.getAccountingType() == AccountingType.EXPENSE }.sumOf { it.amountCents }
    }
    val monthIncomeCents = remember(monthRecords) {
        monthRecords.filter { it.getAccountingType() == AccountingType.INCOME }.sumOf { it.amountCents }
    }
    val monthBalanceCents = monthIncomeCents - monthExpenseCents

    val todayExpenseCents = remember(allRecords, todayDateString) {
        allRecords
            .filter { it.dateString == todayDateString && it.getAccountingType() == AccountingType.EXPENSE }
            .sumOf { it.amountCents }
    }
    val todayIncomeCents = remember(allRecords, todayDateString) {
        allRecords
            .filter { it.dateString == todayDateString && it.getAccountingType() == AccountingType.INCOME }
            .sumOf { it.amountCents }
    }

    val monthExpenseByCategory = remember(monthRecords) {
        monthRecords
            .filter { it.getAccountingType() == AccountingType.EXPENSE }
            .groupBy { it.category }
            .mapValues { (_, list) -> list.sumOf { it.amountCents } }
    }

    val budgetStatuses = remember(monthExpenseByCategory, allBudgets, allCategories) {
        val budgetMap = allBudgets.associateBy { it.category }
        val cats = (monthExpenseByCategory.keys + budgetMap.keys).distinct()
        cats.map { cat ->
            val spent = monthExpenseByCategory[cat] ?: 0L
            val limit = budgetMap[cat]?.monthlyLimitCents ?: 0L
            val ratio = if (limit > 0L) spent.toFloat() / limit.toFloat() else 0f
            BudgetStatus(
                category = cat,
                emoji = AccountingCategories.findEmoji(cat, AccountingType.EXPENSE, allCategories),
                limitCents = limit,
                spentCents = spent,
                ratio = ratio,
                isWarning = limit > 0L && ratio >= 0.8f && ratio < 1.0f,
                isOverspent = limit > 0L && spent > limit
            )
        }.sortedWith(
            compareByDescending<BudgetStatus> { it.isOverspent }
                .thenByDescending { it.limitCents > 0L }
                .thenByDescending { it.spentCents }
        ).take(6)
    }

    val availableCategories = remember(monthRecords) {
        monthRecords.map { it.category }.distinct()
    }

    val filteredRecords = remember(monthRecords, filterType, selectedCategory, searchQuery) {
        monthRecords.filter { record ->
            val matchesType = when (filterType) {
                AccountingFilterType.ALL -> true
                AccountingFilterType.EXPENSE -> record.getAccountingType() == AccountingType.EXPENSE
                AccountingFilterType.INCOME -> record.getAccountingType() == AccountingType.INCOME
                AccountingFilterType.TRANSFER -> record.getAccountingType() == AccountingType.TRANSFER
            }
            val matchesCategory = selectedCategory == null || record.category == selectedCategory
            val matchesQuery = searchQuery.isBlank() ||
                record.category.contains(searchQuery, ignoreCase = true) ||
                record.note.contains(searchQuery, ignoreCase = true) ||
                record.account.contains(searchQuery, ignoreCase = true) ||
                record.targetAccount.contains(searchQuery, ignoreCase = true)
            matchesType && matchesCategory && matchesQuery
        }
    }

    val groupedByDate = remember(filteredRecords) {
        filteredRecords.groupBy { it.dateString }.toSortedMap(compareByDescending { it })
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        floatingActionButton = {
            FloatingActionButton(
                onClick = onAddNewRecord,
                containerColor = AmberTertiary,
                contentColor = Color.White,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.testTag("add_accounting_fab")
            ) {
                Icon(Icons.Default.Add, contentDescription = "记一笔", modifier = Modifier.size(28.dp))
            }
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 92.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header + Today summary + Search Toggle
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "随手记账 · 资产本",
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = "今日支出 ¥${AccountingRecord.formatCentsToYuan(todayExpenseCents)} · 今日收入 ¥${AccountingRecord.formatCentsToYuan(todayIncomeCents)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    IconButton(
                        onClick = { showSearch = !showSearch },
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
                    ) {
                        Icon(
                            imageVector = if (showSearch) Icons.Default.Close else Icons.Default.Search,
                            contentDescription = "搜索账目"
                        )
                    }
                }
            }

            // Search Bar
            item {
                AnimatedVisibility(visible = showSearch) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("搜索分类、账户或备注...") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = AmberTertiary) },
                        trailingIcon = {
                            if (searchQuery.isNotEmpty()) {
                                IconButton(onClick = { searchQuery = "" }) {
                                    Icon(Icons.Default.Clear, contentDescription = "清除")
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            // Total Net Worth Card + Eye Toggle
            item {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("accounting_total_asset_card"),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = IndigoPrimary),
                    elevation = CardDefaults.cardElevation(defaultElevation = 3.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "总资产净值 (${accountSummaries.size}个账户)",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = Color.White.copy(alpha = 0.88f)
                                )
                                IconButton(
                                    onClick = { viewModel.toggleAssetHidden() },
                                    modifier = Modifier
                                        .size(32.dp)
                                        .testTag("accounting_asset_eye_btn")
                                ) {
                                    Icon(
                                        imageVector = if (isAssetHidden) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                        contentDescription = if (isAssetHidden) "显示资产金额" else "隐藏资产金额",
                                        tint = Color.White,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }

                            TextButton(
                                onClick = {
                                    editingAccountSummary = null
                                    showAccountDialog = true
                                },
                                colors = ButtonDefaults.textButtonColors(contentColor = Color.White),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                modifier = Modifier.testTag("accounting_manage_accounts_btn")
                            ) {
                                Icon(Icons.Default.Tune, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("管理/校准账户", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }

                        Text(
                            text = if (isAssetHidden) "¥••••" else "¥${AccountingRecord.formatCentsToYuan(totalAssetCents)}",
                            style = MaterialTheme.typography.headlineLarge,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color.White,
                            modifier = Modifier.testTag("accounting_total_asset_value")
                        )

                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(accountSummaries, key = { it.account.name }) { summary ->
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = Color.White.copy(alpha = 0.16f),
                                    modifier = Modifier
                                        .widthIn(min = 122.dp)
                                        .testTag("accounting_account_card_${summary.account.name}")
                                        .clickable {
                                            editingAccountSummary = summary
                                            showAccountDialog = true
                                        }
                                ) {
                                    Column(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Text(
                                            text = "${summary.account.emoji} ${summary.account.name}",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = Color.White.copy(alpha = 0.92f),
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Text(
                                            text = if (isAssetHidden) "¥••••"
                                            else "¥${AccountingRecord.formatCentsToYuan(summary.currentBalanceCents)}",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = Color.White
                                        )
                                        Text(
                                            text = "本月支 ¥${AccountingRecord.formatCentsToYuan(summary.monthExpenseCents)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color.White.copy(alpha = 0.75f),
                                            fontSize = 10.sp
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Month Switcher
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = {
                            if (selectedMonth == 0) {
                                selectedMonth = 11
                                selectedYear -= 1
                            } else {
                                selectedMonth -= 1
                            }
                            selectedCategory = null
                        }
                    ) {
                        Icon(Icons.Default.ChevronLeft, contentDescription = "上个月")
                    }

                    Text(
                        text = "${selectedYear}年 ${selectedMonth + 1}月",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )

                    IconButton(
                        onClick = {
                            if (selectedMonth == 11) {
                                selectedMonth = 0
                                selectedYear += 1
                            } else {
                                selectedMonth += 1
                            }
                            selectedCategory = null
                        }
                    ) {
                        Icon(Icons.Default.ChevronRight, contentDescription = "下个月")
                    }
                }
            }

            // Monthly Summary Card
            item {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("accounting_summary_card"),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                Brush.horizontalGradient(
                                    colors = listOf(
                                        IndigoPrimary.copy(alpha = 0.10f),
                                        AmberTertiary.copy(alpha = 0.12f)
                                    )
                                )
                            )
                            .padding(16.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(
                                        text = "本月净结余",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = "¥${AccountingRecord.formatCentsToYuan(monthBalanceCents)}",
                                        style = MaterialTheme.typography.headlineSmall,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = if (monthBalanceCents >= 0) IndigoPrimary else Color(0xFFEF4444)
                                    )
                                }
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f)
                                ) {
                                    Text(
                                        text = "${monthRecords.size} 笔流水",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(Color(0xFFEF4444).copy(alpha = 0.10f))
                                        .padding(10.dp)
                                ) {
                                    Column {
                                        Text("本月支出", style = MaterialTheme.typography.labelSmall, color = Color(0xFFEF4444))
                                        Text(
                                            text = "¥${AccountingRecord.formatCentsToYuan(monthExpenseCents)}",
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = Color(0xFFEF4444)
                                        )
                                    }
                                }

                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(TealSecondary.copy(alpha = 0.12f))
                                        .padding(10.dp)
                                ) {
                                    Column {
                                        Text("本月收入", style = MaterialTheme.typography.labelSmall, color = TealSecondary)
                                        Text(
                                            text = "¥${AccountingRecord.formatCentsToYuan(monthIncomeCents)}",
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = TealSecondary
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Monthly Category Breakdown & Budget Warnings Card
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "📊 分类支出与预算预警",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            TextButton(
                                onClick = { showBudgetDialog = true },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                modifier = Modifier.testTag("accounting_budget_btn")
                            ) {
                                Icon(Icons.Default.Savings, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("设预算", fontSize = 12.sp)
                            }
                        }

                        if (budgetStatuses.isEmpty()) {
                            Text(
                                text = "暂无本月支出。可点击右上角「设预算」为餐饮、购物等分类设定月度限额。",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            budgetStatuses.forEach { item ->
                                val barProgress = when {
                                    item.limitCents > 0L -> item.ratio.coerceIn(0f, 1f)
                                    monthExpenseCents > 0L -> (item.spentCents.toFloat() / monthExpenseCents.toFloat()).coerceIn(0f, 1f)
                                    else -> 0f
                                }
                                val barColor = when {
                                    item.isOverspent -> Color(0xFFEF4444)
                                    item.isWarning -> AmberTertiary
                                    item.limitCents > 0L -> TealSecondary
                                    else -> AmberTertiary
                                }
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Text(
                                                text = "${item.emoji} ${item.category}",
                                                style = MaterialTheme.typography.bodySmall,
                                                fontWeight = FontWeight.Medium
                                            )
                                            if (item.isOverspent) {
                                                Surface(
                                                    shape = RoundedCornerShape(6.dp),
                                                    color = Color(0xFFEF4444).copy(alpha = 0.14f)
                                                ) {
                                                    Text(
                                                        text = "超支 ¥${AccountingRecord.formatCentsToYuan(item.spentCents - item.limitCents)}",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = Color(0xFFEF4444),
                                                        fontWeight = FontWeight.Bold,
                                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                                    )
                                                }
                                            } else if (item.isWarning) {
                                                Surface(
                                                    shape = RoundedCornerShape(6.dp),
                                                    color = AmberTertiary.copy(alpha = 0.16f)
                                                ) {
                                                    Text(
                                                        text = "接近预算 ${(item.ratio * 100).toInt()}%",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = AmberTertiary,
                                                        fontWeight = FontWeight.Bold,
                                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                                    )
                                                }
                                            }
                                        }
                                        val rightLabel = if (item.limitCents > 0L) {
                                            "¥${AccountingRecord.formatCentsToYuan(item.spentCents)} / ¥${AccountingRecord.formatCentsToYuan(item.limitCents)}"
                                        } else {
                                            val pct = if (monthExpenseCents > 0L) ((item.spentCents * 100) / monthExpenseCents).toInt() else 0
                                            "¥${AccountingRecord.formatCentsToYuan(item.spentCents)} ($pct%)"
                                        }
                                        Text(
                                            text = rightLabel,
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = if (item.isOverspent) Color(0xFFEF4444) else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    LinearProgressIndicator(
                                        progress = { barProgress },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(7.dp)
                                            .clip(RoundedCornerShape(4.dp)),
                                        color = barColor,
                                        trackColor = barColor.copy(alpha = 0.16f)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Filter Chips Row
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(AccountingFilterType.values()) { type ->
                        FilterChip(
                            selected = filterType == type,
                            onClick = { filterType = type },
                            label = { Text(type.label) },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.testTag("accounting_filter_${type.name.lowercase()}")
                        )
                    }
                    items(availableCategories) { category ->
                        FilterChip(
                            selected = selectedCategory == category,
                            onClick = {
                                selectedCategory = if (selectedCategory == category) null else category
                            },
                            label = { Text(category) },
                            shape = RoundedCornerShape(10.dp)
                        )
                    }
                }
            }

            // Records List or Empty State
            if (groupedByDate.isEmpty()) {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                        )
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(32.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.AccountBalanceWallet,
                                contentDescription = null,
                                tint = AmberTertiary,
                                modifier = Modifier.size(44.dp)
                            )
                            Text(
                                text = "本月暂无符合条件的记账记录",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "支持 10+20(午餐)+30.5 专属键盘、AA 拼单模式、补账模式与跨账户流水汇总",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                groupedByDate.forEach { (dateStr, dayRecords) ->
                    val dayExpense = dayRecords
                        .filter { it.getAccountingType() == AccountingType.EXPENSE }
                        .sumOf { it.amountCents }
                    val dayIncome = dayRecords
                        .filter { it.getAccountingType() == AccountingType.INCOME }
                        .sumOf { it.amountCents }
                    val dailyCategoryTotals = AccountingLedgerCalculator.computeDailyCategoryTotals(dayRecords, allCategories)

                    item(key = "header_$dateStr") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (dateStr == todayDateString) "$dateStr · 今天" else dateStr,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = IndigoPrimary
                                )
                                Text(
                                    text = buildString {
                                        if (dayExpense > 0) append("支 ¥${AccountingRecord.formatCentsToYuan(dayExpense)}")
                                        if (dayExpense > 0 && dayIncome > 0) append("  ")
                                        if (dayIncome > 0) append("收 ¥${AccountingRecord.formatCentsToYuan(dayIncome)}")
                                    },
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            if (dailyCategoryTotals.isNotEmpty()) {
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    items(dailyCategoryTotals, key = { "${dateStr}_${it.category}" }) { catTotal ->
                                        val breakdownSuffix = if (catTotal.recordCount > 1 && catTotal.accountBreakdownText.contains("+")) {
                                            " (${catTotal.accountBreakdownText})"
                                        } else {
                                            ""
                                        }
                                        Surface(
                                            shape = RoundedCornerShape(10.dp),
                                            color = AmberTertiary.copy(alpha = 0.12f),
                                            modifier = Modifier.testTag("daily_cat_summary_${dateStr}_${catTotal.category}")
                                        ) {
                                            Text(
                                                text = "${catTotal.emoji} ${catTotal.category} ${catTotal.recordCount}笔 ¥${AccountingRecord.formatCentsToYuan(catTotal.totalCents)}$breakdownSuffix",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    items(dayRecords, key = { it.id }) { record ->
                        AccountingRecordCard(
                            record = record,
                            customCategories = allCategories,
                            onEdit = { onEditRecord(record) },
                            onDelete = { pendingDeleteRecord = record }
                        )
                    }
                }
            }
        }
    }

    if (showAccountDialog) {
        AccountCalibrationDialog(
            initialSummary = editingAccountSummary,
            allSummaries = accountSummaries,
            onDismiss = {
                showAccountDialog = false
                editingAccountSummary = null
            },
            onSaveAccount = { existingId, oldName, name, emoji, desiredBalanceCents, deltaCents ->
                viewModel.saveOrCalibrateAccount(
                    existingId = existingId,
                    oldName = oldName,
                    name = name,
                    emoji = emoji,
                    desiredBalanceCents = desiredBalanceCents,
                    transactionDeltaCents = deltaCents
                )
            },
            onDeleteAccount = { id ->
                viewModel.deleteAccount(id)
            }
        )
    }

    if (showBudgetDialog) {
        CategoryBudgetDialog(
            customCategories = allCategories,
            existingBudgets = allBudgets,
            onDismiss = { showBudgetDialog = false },
            onSaveBudget = { category, limitCents ->
                viewModel.saveCategoryBudget(category, limitCents)
            },
            onDeleteBudget = { category ->
                viewModel.deleteCategoryBudget(category)
            }
        )
    }

    pendingDeleteRecord?.let { recordToDelete ->
        AlertDialog(
            onDismissRequest = { pendingDeleteRecord = null },
            title = { Text("确认删除这笔账目？", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "${recordToDelete.dateString} · ${recordToDelete.category} ${recordToDelete.formattedAmount(withSymbol = true)}",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = when {
                            recordToDelete.isBackfill ->
                                "该记录为补账（未扣减账户余额），删除后将同步移出月度统计且无法恢复。"
                            recordToDelete.isAaMode ->
                                "AA 拼单记录（${recordToDelete.account} 实付 ¥${AccountingRecord.formatCentsToYuan(recordToDelete.aaTotalPaidCents)}，" +
                                    "${recordToDelete.targetAccount.ifBlank { recordToDelete.account }} 收回 ¥${AccountingRecord.formatCentsToYuan(recordToDelete.aaReceivedCents)}），删除后将同步恢复两个账户余额。"
                            else ->
                                "账户：${recordToDelete.account}，删除后将同步恢复账户余额影响且无法找回。"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deleteAccountingRecord(recordToDelete)
                        pendingDeleteRecord = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.testTag("accounting_confirm_delete_btn")
                ) {
                    Text("确认删除")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteRecord = null }) {
                    Text("取消")
                }
            }
        )
    }
}

@Composable
private fun AccountingRecordCard(
    record: AccountingRecord,
    customCategories: List<AccountingCategoryEntity>,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val type = record.getAccountingType()
    val amountColor = when (type) {
        AccountingType.INCOME -> TealSecondary
        AccountingType.EXPENSE -> Color(0xFFEF4444)
        AccountingType.TRANSFER -> IndigoPrimary
    }
    val accountBadgeText = when {
        type == AccountingType.TRANSFER && record.targetAccount.isNotBlank() ->
            "${record.account} → ${record.targetAccount}"
        record.isAaMode ->
            "${record.account}付 · ${record.targetAccount.ifBlank { record.account }}收AA"
        else -> record.account
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("accounting_record_card_${record.id}")
            .clickable { onEdit() },
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.5.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(amountColor.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center
            ) {
                Text(text = record.getEmoji(customCategories), style = MaterialTheme.typography.titleLarge)
            }

            Column(modifier = Modifier.weight(1f)) {
                @OptIn(ExperimentalLayoutApi::class)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = if (type == AccountingType.TRANSFER) "内部转账" else record.category,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
                    ) {
                        Text(
                            text = accountBadgeText,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    if (record.isAaMode) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = IndigoPrimary.copy(alpha = 0.14f),
                            modifier = Modifier.testTag("accounting_aa_badge_${record.id}")
                        ) {
                            Text(
                                text = "AA · 实付¥${AccountingRecord.formatCentsToYuan(record.aaTotalPaidCents)} 回¥${AccountingRecord.formatCentsToYuan(record.aaReceivedCents)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = IndigoPrimary,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                    if (record.isBackfill) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = AmberTertiary.copy(alpha = 0.16f),
                            modifier = Modifier.testTag("accounting_backfill_badge_${record.id}")
                        ) {
                            Text(
                                text = "补账·不扣余额",
                                style = MaterialTheme.typography.labelSmall,
                                color = AmberTertiary,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
                if (record.note.isNotBlank()) {
                    Text(
                        text = record.note,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = record.formattedAmount(withSymbol = true),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.ExtraBold,
                    color = amountColor
                )
            }

            IconButton(
                onClick = onDelete,
                modifier = Modifier.size(32.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.DeleteOutline,
                    contentDescription = "删除账目",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}
