package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.AccountingAccountSummary
import com.example.data.model.AccountingBudgetEntity
import com.example.data.model.AccountingCategories
import com.example.data.model.AccountingCategoryEntity
import com.example.data.model.AccountingRecord
import com.example.data.model.AccountingType
import com.example.ui.theme.AmberTertiary
import com.example.ui.theme.IndigoPrimary
import com.example.ui.theme.TealSecondary

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AccountCalibrationDialog(
    initialSummary: AccountingAccountSummary? = null,
    allSummaries: List<AccountingAccountSummary>,
    onDismiss: () -> Unit,
    onSaveAccount: (
        existingId: Long,
        oldName: String?,
        name: String,
        emoji: String,
        desiredBalanceCents: Long,
        transactionDeltaCents: Long
    ) -> Unit,
    onDeleteAccount: (Long) -> Unit
) {
    var selectedSummary by remember(initialSummary) { mutableStateOf(initialSummary) }
    var isCreatingNew by remember(initialSummary) { mutableStateOf(initialSummary == null) }

    var accountName by remember(selectedSummary, isCreatingNew) {
        mutableStateOf(if (isCreatingNew) "" else selectedSummary?.account?.name.orEmpty())
    }
    var selectedEmoji by remember(selectedSummary, isCreatingNew) {
        mutableStateOf(if (isCreatingNew) "💳" else selectedSummary?.account?.emoji ?: "💳")
    }
    var balanceText by remember(selectedSummary, isCreatingNew) {
        mutableStateOf(
            if (isCreatingNew) "0.00"
            else AccountingRecord.formatCentsToYuan(selectedSummary?.currentBalanceCents ?: 0L)
        )
    }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val emojiOptions = listOf("💬", "💠", "🏦", "💵", "💳", "👛", "🪙", "📈")

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Card(
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .testTag("account_calibration_dialog"),
            shape = RoundedCornerShape(22.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (isCreatingNew) "新增资金账户" else "校准账户与余额",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "关闭")
                    }
                }

                // Quick switcher across existing accounts + "+ 新增"
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(allSummaries, key = { it.account.name }) { summary ->
                        val active = !isCreatingNew && selectedSummary?.account?.name == summary.account.name
                        FilterChip(
                            selected = active,
                            onClick = {
                                isCreatingNew = false
                                selectedSummary = summary
                                errorMsg = null
                            },
                            label = { Text("${summary.account.emoji} ${summary.account.name}") }
                        )
                    }
                    item {
                        FilterChip(
                            selected = isCreatingNew,
                            onClick = {
                                isCreatingNew = true
                                selectedSummary = null
                                errorMsg = null
                            },
                            leadingIcon = {
                                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            },
                            label = { Text("新增账户") },
                            modifier = Modifier.testTag("account_dialog_new_chip")
                        )
                    }
                }

                // Emoji picker
                Text(
                    text = "账户图标",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    emojiOptions.forEach { em ->
                        val chosen = selectedEmoji == em
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(
                                    if (chosen) IndigoPrimary.copy(alpha = 0.16f)
                                    else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                                )
                                .border(
                                    width = if (chosen) 1.5.dp else 0.dp,
                                    color = if (chosen) IndigoPrimary else Color.Transparent,
                                    shape = RoundedCornerShape(10.dp)
                                )
                                .clickable { selectedEmoji = em },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(em, style = MaterialTheme.typography.titleMedium)
                        }
                    }
                }

                OutlinedTextField(
                    value = accountName,
                    onValueChange = {
                        accountName = it
                        errorMsg = null
                    },
                    label = { Text("账户名称") },
                    placeholder = { Text("例如：招行储蓄卡、零钱通、现金钱包") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("account_name_input")
                )

                OutlinedTextField(
                    value = balanceText,
                    onValueChange = { input ->
                        val filtered = input.filter { it.isDigit() || it == '.' || it == '-' }
                        balanceText = filtered
                        errorMsg = null
                    },
                    label = { Text("当前实际余额 (元)") },
                    placeholder = { Text("0.00 (信用卡欠款可填负数)") },
                    prefix = { Text("¥ ", fontWeight = FontWeight.Bold, color = IndigoPrimary) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    supportingText = {
                        Text("修改当前余额会自动反推校准基准，不会篡改历史流水")
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("account_balance_input")
                )

                if (errorMsg != null) {
                    Text(
                        text = errorMsg ?: "",
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    val existing = selectedSummary
                    if (!isCreatingNew && existing != null && existing.account.id > 0L && allSummaries.size > 1) {
                        OutlinedButton(
                            onClick = {
                                onDeleteAccount(existing.account.id)
                                onDismiss()
                            },
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFEF4444)),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Icon(Icons.Default.DeleteOutline, contentDescription = "删除账户", modifier = Modifier.size(18.dp))
                        }
                    }

                    OutlinedButton(
                        onClick = onDismiss,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                    ) {
                        Text("取消")
                    }

                    Button(
                        onClick = {
                            val cleanName = accountName.trim()
                            if (cleanName.isEmpty()) {
                                errorMsg = "请输入账户名称"
                                return@Button
                            }
                            val desiredCents = AccountingRecord.parseSignedYuanToCents(balanceText)
                            if (desiredCents == null) {
                                errorMsg = "请输入有效的余额数字"
                                return@Button
                            }
                            val target = if (isCreatingNew) null else selectedSummary
                            if (isCreatingNew && allSummaries.any { it.account.name == cleanName }) {
                                errorMsg = "已存在同名账户，请直接选择上方对应账户进行校准"
                                return@Button
                            }
                            val deltaCents = if (target != null) {
                                target.currentBalanceCents - target.account.initialBalanceCents
                            } else {
                                0L
                            }
                            onSaveAccount(
                                target?.account?.id ?: 0L,
                                target?.account?.name,
                                cleanName,
                                selectedEmoji,
                                desiredCents,
                                deltaCents
                            )
                            onDismiss()
                        },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = IndigoPrimary),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("account_save_button")
                    ) {
                        Text("保存账户", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CategoryBudgetDialog(
    customCategories: List<AccountingCategoryEntity>,
    existingBudgets: List<AccountingBudgetEntity>,
    onDismiss: () -> Unit,
    onSaveBudget: (category: String, monthlyLimitCents: Long) -> Unit,
    onDeleteBudget: (category: String) -> Unit
) {
    val allExpenseCategories = remember(customCategories) {
        val builtIn = AccountingCategories.expenseCategories.map { it.name to it.emoji }
        val custom = customCategories
            .filter { it.type == AccountingType.EXPENSE.name }
            .map { it.name to it.emoji }
        (builtIn + custom).distinctBy { it.first }
    }

    var selectedCategory by remember { mutableStateOf(allExpenseCategories.firstOrNull()?.first ?: "餐饮") }
    val matchedBudget = existingBudgets.firstOrNull { it.category == selectedCategory }
    var limitText by remember(selectedCategory, matchedBudget) {
        mutableStateOf(
            if (matchedBudget != null) AccountingRecord.formatCentsToYuan(matchedBudget.monthlyLimitCents) else ""
        )
    }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Card(
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .testTag("category_budget_dialog"),
            shape = RoundedCornerShape(22.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "分类月度预算设置",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "关闭")
                    }
                }

                Text(
                    text = "选择需要控制开支的分类，达到 80% 提示接近预算，超支后自动红色预警。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    allExpenseCategories.forEach { (name, emoji) ->
                        val isSelected = selectedCategory == name
                        val hasBudget = existingBudgets.any { it.category == name }
                        FilterChip(
                            selected = isSelected,
                            onClick = {
                                selectedCategory = name
                                errorMsg = null
                            },
                            label = {
                                Text(if (hasBudget) "$emoji $name •" else "$emoji $name")
                            },
                            modifier = Modifier.testTag("budget_cat_chip_$name")
                        )
                    }
                }

                OutlinedTextField(
                    value = limitText,
                    onValueChange = { input ->
                        val filtered = input.filter { it.isDigit() || it == '.' }
                        limitText = filtered
                        errorMsg = null
                    },
                    label = { Text("「$selectedCategory」每月预算上限 (元)") },
                    placeholder = { Text("例如：1500") },
                    prefix = { Text("¥ ", fontWeight = FontWeight.Bold, color = AmberTertiary) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("budget_limit_input")
                )

                if (errorMsg != null) {
                    Text(
                        text = errorMsg ?: "",
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall
                    )
                }

                if (existingBudgets.isNotEmpty()) {
                    Text(
                        text = "已配置的月预算",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        existingBudgets.forEach { budget ->
                            val em = AccountingCategories.findEmoji(
                                budget.category,
                                AccountingType.EXPENSE,
                                customCategories
                            )
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "$em ${budget.category}：¥${AccountingRecord.formatCentsToYuan(budget.monthlyLimitCents)}/月",
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    IconButton(
                                        onClick = { onDeleteBudget(budget.category) },
                                        modifier = Modifier.size(28.dp)
                                    ) {
                                        Icon(
                                            Icons.Default.DeleteOutline,
                                            contentDescription = "删除预算",
                                            modifier = Modifier.size(16.dp),
                                            tint = Color(0xFFEF4444)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (matchedBudget != null) {
                        OutlinedButton(
                            onClick = {
                                onDeleteBudget(selectedCategory)
                                limitText = ""
                            },
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFEF4444)),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Text("清除")
                        }
                    }

                    OutlinedButton(
                        onClick = onDismiss,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                    ) {
                        Text("关闭")
                    }

                    Button(
                        onClick = {
                            val cents = AccountingRecord.parseYuanToCents(limitText)
                            if (cents == null || cents <= 0L) {
                                errorMsg = "请输入大于 0 的有效预算金额"
                                return@Button
                            }
                            onSaveBudget(selectedCategory, cents)
                            onDismiss()
                        },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = TealSecondary),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("budget_save_button")
                    ) {
                        Text("保存预算", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
