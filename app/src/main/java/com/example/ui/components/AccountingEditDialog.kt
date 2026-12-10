package com.example.ui.components

import android.app.DatePickerDialog
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.AccountingAccountEntity
import com.example.data.model.AccountingCategories
import com.example.data.model.AccountingCategory
import com.example.data.model.AccountingCategoryEntity
import com.example.data.model.AccountingRecord
import com.example.data.model.AccountingType
import com.example.ui.theme.AmberTertiary
import com.example.ui.theme.IndigoPrimary
import com.example.ui.theme.TealSecondary
import com.example.util.AmountExpressionParser
import com.example.util.FileHelper
import java.util.Calendar
import java.util.Locale
import kotlin.math.roundToLong

private enum class KeypadTarget {
    MAIN,
    AA_PAID,
    AA_RECEIVED
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AccountingEditDialog(
    record: AccountingRecord? = null,
    accounts: List<AccountingAccountEntity> = AccountingCategories.defaultAccountEntities(),
    customCategories: List<AccountingCategoryEntity> = emptyList(),
    onDismiss: () -> Unit,
    onSaveRecords: (List<AccountingRecord>) -> Unit,
    onAddCustomCategory: (name: String, emoji: String, type: AccountingType) -> Unit = { _, _, _ -> },
    onQuickAddAccount: (name: String, emoji: String, initialBalanceCents: Long) -> Unit = { _, _, _ -> }
) {
    val context = LocalContext.current

    val effectiveAccounts = remember(accounts) {
        if (accounts.isNotEmpty()) accounts else AccountingCategories.defaultAccountEntities()
    }

    var selectedType by remember {
        mutableStateOf(record?.getAccountingType() ?: AccountingType.EXPENSE)
    }
    var isAaMode by remember {
        mutableStateOf(record?.isAaMode == true && record.getAccountingType() == AccountingType.EXPENSE)
    }
    var amountText by remember {
        mutableStateOf(
            if (record != null && !record.isAaMode) AccountingRecord.formatCentsToYuan(record.amountCents) else ""
        )
    }
    var aaPaidText by remember {
        mutableStateOf(
            if (record != null && record.isAaMode && record.aaTotalPaidCents > 0L) {
                AccountingRecord.formatCentsToYuan(record.aaTotalPaidCents)
            } else {
                ""
            }
        )
    }
    var aaReceivedText by remember {
        mutableStateOf(
            if (record != null && record.isAaMode && record.aaReceivedCents > 0L) {
                AccountingRecord.formatCentsToYuan(record.aaReceivedCents)
            } else {
                ""
            }
        )
    }
    var keypadTarget by remember {
        mutableStateOf(if (record?.isAaMode == true) KeypadTarget.AA_PAID else KeypadTarget.MAIN)
    }
    var isBackfill by remember {
        mutableStateOf(record?.isBackfill ?: false)
    }
    var selectedCategory by remember {
        mutableStateOf(
            record?.category
                ?: when (selectedType) {
                    AccountingType.EXPENSE -> "餐饮"
                    AccountingType.INCOME -> "工资"
                    AccountingType.TRANSFER -> "账户转账"
                }
        )
    }
    var selectedAccount by remember {
        mutableStateOf(record?.account ?: effectiveAccounts.first().name)
    }
    var selectedTargetAccount by remember {
        mutableStateOf(
            record?.targetAccount?.takeIf { it.isNotBlank() }
                ?: effectiveAccounts.firstOrNull { it.name == "微信" && it.name != selectedAccount }?.name
                ?: effectiveAccounts.firstOrNull { it.name != selectedAccount }?.name
                ?: effectiveAccounts.first().name
        )
    }
    var noteText by remember {
        mutableStateOf(record?.note ?: "")
    }
    var dateString by remember {
        mutableStateOf(record?.dateString ?: FileHelper.getTodayDateString())
    }
    var amountError by remember { mutableStateOf<String?>(null) }

    // Inline creators & per-item parenthesized note composer
    var showParenNoteBar by remember { mutableStateOf(false) }
    var parenNoteDraft by remember { mutableStateOf("") }

    var showAddCategoryRow by remember { mutableStateOf(false) }
    var newCategoryName by remember { mutableStateOf("") }
    var newCategoryEmoji by remember { mutableStateOf("🧋") }

    var showAddAccountRow by remember { mutableStateOf(false) }
    var newAccountName by remember { mutableStateOf("") }
    var newAccountBalance by remember { mutableStateOf("") }

    val categories = remember(selectedType, customCategories) {
        val base = when (selectedType) {
            AccountingType.EXPENSE -> AccountingCategories.expenseCategories
            AccountingType.INCOME -> AccountingCategories.incomeCategories
            AccountingType.TRANSFER -> emptyList()
        }
        val extra = customCategories
            .filter { it.type == selectedType.name }
            .map { AccountingCategory(it.name, it.emoji, selectedType, isCustom = true) }
        (base + extra).distinctBy { it.name }
    }

    val accentColor = when (selectedType) {
        AccountingType.EXPENSE -> Color(0xFFEF4444)
        AccountingType.INCOME -> TealSecondary
        AccountingType.TRANSFER -> IndigoPrimary
    }

    val parsedExpression = remember(amountText) {
        if (amountText.isBlank()) null else AmountExpressionParser.parse(amountText)
    }

    val parsedAaPaid = remember(aaPaidText) {
        if (aaPaidText.isBlank()) null
        else AmountExpressionParser.parse(aaPaidText).takeIf { it.isValid }?.totalCents
            ?: AccountingRecord.parseYuanToCents(aaPaidText)
    }
    val parsedAaReceived = remember(aaReceivedText) {
        if (aaReceivedText.isBlank()) 0L
        else AmountExpressionParser.parse(aaReceivedText).takeIf { it.isValid }?.totalCents
            ?: AccountingRecord.parseNonNegativeYuanToCents(aaReceivedText)
    }

    fun getCurrentTargetText(): String = when (keypadTarget) {
        KeypadTarget.MAIN -> amountText
        KeypadTarget.AA_PAID -> aaPaidText
        KeypadTarget.AA_RECEIVED -> aaReceivedText
    }

    fun setCurrentTargetText(newValue: String) {
        when (keypadTarget) {
            KeypadTarget.MAIN -> amountText = newValue
            KeypadTarget.AA_PAID -> aaPaidText = newValue
            KeypadTarget.AA_RECEIVED -> aaReceivedText = newValue
        }
    }

    fun appendKeypadToken(token: String) {
        amountError = null
        val cur = getCurrentTargetText()
        when (token) {
            "BACKSPACE" -> {
                if (cur.isNotEmpty()) {
                    setCurrentTargetText(cur.dropLast(1))
                }
            }
            "CLEAR" -> {
                setCurrentTargetText("")
                showParenNoteBar = false
                parenNoteDraft = ""
            }
            "+", "-" -> {
                if (cur.isEmpty()) return
                val last = cur.last()
                if (last == '+' || last == '-' || last == '(') return
                setCurrentTargetText(cur + token)
            }
            "." -> {
                if (cur.isEmpty() || cur.last() == '+' || cur.last() == '-') {
                    setCurrentTargetText(cur + "0.")
                } else {
                    val lastSegment = cur.substringAfterLast('+').substringAfterLast('-')
                    if (!lastSegment.contains('.') && !lastSegment.contains('(') && !lastSegment.contains(')')) {
                        setCurrentTargetText("$cur.")
                    }
                }
            }
            else -> {
                if (cur.endsWith(")")) {
                    setCurrentTargetText("$cur+$token")
                } else {
                    setCurrentTargetText(cur + token)
                }
            }
        }
    }

    fun insertParenNote(noteValue: String) {
        val clean = noteValue.trim().replace("(", "").replace(")", "").replace("（", "").replace("）", "")
        if (clean.isEmpty()) {
            showParenNoteBar = false
            return
        }
        val cur = getCurrentTargetText()
        val lastSeg = cur.substringAfterLast('+').substringAfterLast('-')
        val hasNumericPrefix = lastSeg.isNotEmpty() && lastSeg.first().isDigit()
        if (!hasNumericPrefix) {
            amountError = "请先用数字键盘输入金额，再为该笔添加(备注)"
            return
        }
        val trimmedExpr = if (lastSeg.contains('(') && cur.endsWith(")")) {
            val idx = cur.lastIndexOf('(')
            cur.substring(0, idx)
        } else {
            cur
        }
        setCurrentTargetText("$trimmedExpr($clean)")
        parenNoteDraft = ""
        showParenNoteBar = false
        amountError = null
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Card(
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .fillMaxHeight(0.92f)
                .testTag("accounting_edit_dialog"),
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(18.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (record == null) "记一笔 / 专属算式键盘" else "编辑账目",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "关闭")
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Expense vs Income vs Transfer segmented row
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                            .padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        AccountingType.values().forEach { type ->
                            val isSelected = selectedType == type
                            val pillColor = when (type) {
                                AccountingType.EXPENSE -> Color(0xFFEF4444)
                                AccountingType.INCOME -> TealSecondary
                                AccountingType.TRANSFER -> IndigoPrimary
                            }
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 44.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (isSelected) pillColor else Color.Transparent)
                                    .testTag("accounting_type_${type.name.lowercase()}")
                                    .clickable {
                                        selectedType = type
                                        showAddCategoryRow = false
                                        amountError = null
                                        if (type != AccountingType.EXPENSE) {
                                            isAaMode = false
                                            keypadTarget = KeypadTarget.MAIN
                                        } else if (isAaMode) {
                                            keypadTarget = KeypadTarget.AA_PAID
                                        }
                                        if (type == AccountingType.TRANSFER) {
                                            isBackfill = false
                                        }
                                        when (type) {
                                            AccountingType.TRANSFER -> {
                                                selectedCategory = "账户转账"
                                                if (selectedTargetAccount == selectedAccount) {
                                                    selectedTargetAccount = effectiveAccounts
                                                        .firstOrNull { it.name != selectedAccount }?.name
                                                        ?: selectedAccount
                                                }
                                            }
                                            AccountingType.EXPENSE -> {
                                                val has = AccountingCategories.expenseCategories.any { it.name == selectedCategory } ||
                                                    customCategories.any { it.type == type.name && it.name == selectedCategory }
                                                if (!has) selectedCategory = "餐饮"
                                            }
                                            AccountingType.INCOME -> {
                                                val has = AccountingCategories.incomeCategories.any { it.name == selectedCategory } ||
                                                    customCategories.any { it.type == type.name && it.name == selectedCategory }
                                                if (!has) selectedCategory = "工资"
                                            }
                                        }
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = type.label,
                                    color = if (isSelected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }

                    // AA Split-Bill Mode Toggle (only under Expense)
                    if (selectedType == AccountingType.EXPENSE) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (isAaMode) IndigoPrimary.copy(alpha = 0.12f)
                            else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Group,
                                        contentDescription = null,
                                        tint = if (isAaMode) IndigoPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Column {
                                        Text(
                                            text = "AA 拼单模式（垫付后收他人转回）",
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = if (isAaMode) IndigoPrimary else MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = "如银行卡实付、微信收对方转账（支持精确或四舍五入），计为一笔净支出",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                Switch(
                                    checked = isAaMode,
                                    onCheckedChange = { enabled ->
                                        isAaMode = enabled
                                        amountError = null
                                        if (enabled) {
                                            if (aaPaidText.isBlank() && amountText.isNotBlank()) {
                                                aaPaidText = amountText
                                            }
                                            if (selectedTargetAccount == selectedAccount || selectedTargetAccount.isBlank()) {
                                                selectedTargetAccount = effectiveAccounts
                                                    .firstOrNull { it.name == "微信" && it.name != selectedAccount }?.name
                                                    ?: effectiveAccounts.firstOrNull { it.name != selectedAccount }?.name
                                                    ?: selectedAccount
                                            }
                                            keypadTarget = KeypadTarget.AA_PAID
                                        } else {
                                            if (amountText.isBlank() && aaPaidText.isNotBlank()) {
                                                amountText = aaPaidText
                                            }
                                            keypadTarget = KeypadTarget.MAIN
                                        }
                                    },
                                    modifier = Modifier.testTag("accounting_aa_switch")
                                )
                            }
                        }
                    }

                    if (!isAaMode) {
                        // Standard Single / Multi-split Amount Expression Display Box
                        OutlinedTextField(
                            value = amountText,
                            onValueChange = { input ->
                                amountText = input
                                amountError = null
                            },
                            label = { Text("金额 / 带备注算式 (如 10+20(午餐)+30.5)") },
                            placeholder = { Text("点击下方专属键盘输入：10+20(午餐)+30.5") },
                            prefix = {
                                Text(
                                    text = "¥ ",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 18.sp,
                                    color = accentColor
                                )
                            },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
                            singleLine = true,
                            isError = amountError != null,
                            supportingText = amountError?.let { { Text(it) } },
                            modifier = Modifier
                                .fillMaxWidth()
                                .onFocusChanged { if (it.isFocused) keypadTarget = KeypadTarget.MAIN }
                                .testTag("accounting_amount_input"),
                            shape = RoundedCornerShape(14.dp)
                        )

                        // Live Expression Preview Banner
                        if (parsedExpression != null && parsedExpression.isValid &&
                            (parsedExpression.isMultiAddSplit ||
                                parsedExpression.splitItems.any { it.itemNote.isNotBlank() } ||
                                amountText.contains("+") || amountText.contains("-") ||
                                amountText.contains("＋") || amountText.contains("－"))
                        ) {
                            val totalText = AccountingRecord.formatCentsToYuan(parsedExpression.totalCents)
                            val bannerText = if (record == null && parsedExpression.isMultiAddSplit && selectedType != AccountingType.TRANSFER) {
                                val itemsText = parsedExpression.splitItems.joinToString(" · ") { item ->
                                    val noteSuffix = if (item.itemNote.isNotBlank()) "(${item.itemNote})" else ""
                                    "¥${AccountingRecord.formatCentsToYuan(item.amountCents)}$noteSuffix"
                                }
                                "✨ 拆分为 ${parsedExpression.splitItems.size} 笔：$itemsText（合计 ¥$totalText）"
                            } else {
                                val singleNote = parsedExpression.splitItems.firstOrNull()?.itemNote.orEmpty()
                                val suffix = if (singleNote.isNotBlank()) " · 备注：$singleNote" else ""
                                "🧮 算式结果：¥$totalText$suffix"
                            }
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = accentColor.copy(alpha = 0.10f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("accounting_expression_preview")
                            ) {
                                Text(
                                    text = bannerText,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = accentColor,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                )
                            }
                        }
                    } else {
                        // AA Mode Dual Inputs: Paid Total & Received Reimbursement
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = aaPaidText,
                                onValueChange = {
                                    aaPaidText = it
                                    amountError = null
                                },
                                label = { Text("我实付总额 *") },
                                placeholder = { Text("如 100") },
                                prefix = {
                                    Text("¥", fontWeight = FontWeight.Bold, color = Color(0xFFEF4444))
                                },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = Color(0xFFEF4444),
                                    unfocusedBorderColor = if (keypadTarget == KeypadTarget.AA_PAID) Color(0xFFEF4444) else MaterialTheme.colorScheme.outline
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .onFocusChanged { if (it.isFocused) keypadTarget = KeypadTarget.AA_PAID }
                                    .testTag("accounting_aa_paid_input"),
                                shape = RoundedCornerShape(14.dp)
                            )

                            OutlinedTextField(
                                value = aaReceivedText,
                                onValueChange = {
                                    aaReceivedText = it
                                    amountError = null
                                },
                                label = { Text("他人转回金额") },
                                placeholder = { Text("如 48 或 50") },
                                prefix = {
                                    Text("¥", fontWeight = FontWeight.Bold, color = TealSecondary)
                                },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = TealSecondary,
                                    unfocusedBorderColor = if (keypadTarget == KeypadTarget.AA_RECEIVED) TealSecondary else MaterialTheme.colorScheme.outline
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .onFocusChanged { if (it.isFocused) keypadTarget = KeypadTarget.AA_RECEIVED }
                                    .testTag("accounting_aa_received_input"),
                                shape = RoundedCornerShape(14.dp)
                            )
                        }

                        // Quick Target Toggle for Keypad + 1-tap AA Split Helpers
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            FilterChip(
                                selected = keypadTarget == KeypadTarget.AA_PAID,
                                onClick = { keypadTarget = KeypadTarget.AA_PAID },
                                label = { Text("键盘输入：实付", fontSize = 11.sp) },
                                modifier = Modifier.testTag("accounting_aa_focus_paid")
                            )
                            FilterChip(
                                selected = keypadTarget == KeypadTarget.AA_RECEIVED,
                                onClick = { keypadTarget = KeypadTarget.AA_RECEIVED },
                                label = { Text("键盘输入：转回", fontSize = 11.sp) },
                                modifier = Modifier.testTag("accounting_aa_focus_received")
                            )
                        }

                        // 1-Tap AA Calculation Chips
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            val helpers = listOf(
                                "对半(50%)" to { paid: Long -> paid / 2L },
                                "3人AA(收2/3)" to { paid: Long -> ((paid * 2.0) / 3.0).roundToLong() },
                                "4人AA(收3/4)" to { paid: Long -> ((paid * 3.0) / 4.0).roundToLong() }
                            )
                            items(helpers) { (label, calcFn) ->
                                AssistChip(
                                    onClick = {
                                        val paidCents = parsedAaPaid
                                        if (paidCents == null || paidCents <= 0L) {
                                            amountError = "请先输入我实付总额"
                                        } else {
                                            amountError = null
                                            aaReceivedText = AccountingRecord.formatCentsToYuan(calcFn(paidCents))
                                            keypadTarget = KeypadTarget.AA_RECEIVED
                                        }
                                    },
                                    label = { Text(label, fontSize = 12.sp) },
                                    modifier = Modifier.testTag("accounting_aa_helper_$label")
                                )
                            }
                        }

                        if (amountError != null) {
                            Text(
                                text = amountError!!,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }

                        // Live AA Balance Impact Preview
                        if (parsedAaPaid != null && parsedAaPaid > 0L && parsedAaReceived != null && parsedAaReceived <= parsedAaPaid) {
                            val netCents = parsedAaPaid - parsedAaReceived
                            val receiveAccount = selectedTargetAccount.ifBlank { selectedAccount }
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = IndigoPrimary.copy(alpha = 0.10f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("accounting_aa_preview")
                            ) {
                                Text(
                                    text = "👥 实付(${selectedAccount}) -¥${AccountingRecord.formatCentsToYuan(parsedAaPaid)} · " +
                                        "收回($receiveAccount) +¥${AccountingRecord.formatCentsToYuan(parsedAaReceived)} → " +
                                        "记为一笔净支出 ¥${AccountingRecord.formatCentsToYuan(netCents)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = IndigoPrimary,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                )
                            }
                        }
                    }

                    // Inline Parenthesized Note Composer triggered by "(备注)" key
                    AnimatedVisibility(visible = showParenNoteBar && !isAaMode) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = IndigoPrimary.copy(alpha = 0.08f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("accounting_paren_note_bar")
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "为当前数字添加括弧备注 (例如 20(午餐))",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = IndigoPrimary
                                )
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    val quickNotes = listOf("早餐", "午餐", "晚餐", "咖啡", "零食", "交通", "日用")
                                    items(quickNotes) { tag ->
                                        AssistChip(
                                            onClick = { insertParenNote(tag) },
                                            label = { Text(tag, fontSize = 12.sp) }
                                        )
                                    }
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedTextField(
                                        value = parenNoteDraft,
                                        onValueChange = { parenNoteDraft = it },
                                        placeholder = { Text("输入单笔备注...") },
                                        singleLine = true,
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("accounting_paren_note_input"),
                                        shape = RoundedCornerShape(10.dp)
                                    )
                                    Button(
                                        onClick = { insertParenNote(parenNoteDraft) },
                                        enabled = parenNoteDraft.isNotBlank(),
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.testTag("accounting_paren_note_confirm")
                                    ) {
                                        Text("插入")
                                    }
                                }
                            }
                        }
                    }

                    // Dedicated Accounting Custom Keypad (0-9, ., +, -, (备注), Backspace, Clear)
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.36f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("accounting_custom_keypad")
                    ) {
                        Column(
                            modifier = Modifier.padding(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            val keypadRows = listOf(
                                listOf("7", "8", "9", "BACKSPACE"),
                                listOf("4", "5", "6", "+"),
                                listOf("1", "2", "3", "-"),
                                listOf(".", "0", "PAREN_NOTE", "CLEAR")
                            )
                            keypadRows.forEach { rowKeys ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    rowKeys.forEach { key ->
                                        val isOp = key == "+" || key == "-"
                                        val isParen = key == "PAREN_NOTE"
                                        val isAction = key == "BACKSPACE" || key == "CLEAR"
                                        val bgColor = when {
                                            isOp -> accentColor.copy(alpha = 0.16f)
                                            isParen -> IndigoPrimary.copy(alpha = 0.15f)
                                            isAction -> MaterialTheme.colorScheme.surfaceVariant
                                            else -> MaterialTheme.colorScheme.surface
                                        }
                                        val fgColor = when {
                                            isOp -> accentColor
                                            isParen -> IndigoPrimary
                                            isAction -> MaterialTheme.colorScheme.onSurfaceVariant
                                            else -> MaterialTheme.colorScheme.onSurface
                                        }
                                        val tagSuffix = when (key) {
                                            "+" -> "plus"
                                            "-" -> "minus"
                                            "." -> "dot"
                                            "PAREN_NOTE" -> "paren_note"
                                            "BACKSPACE" -> "backspace"
                                            "CLEAR" -> "clear"
                                            else -> key
                                        }
                                        Surface(
                                            shape = RoundedCornerShape(12.dp),
                                            color = bgColor,
                                            tonalElevation = if (!isAction) 1.dp else 0.dp,
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(46.dp)
                                                .testTag("accounting_key_$tagSuffix")
                                                .clickable {
                                                    if (isParen) {
                                                        if (isAaMode) {
                                                            amountError = "AA 模式下请在下方的「整单补充备注」填写备注"
                                                        } else {
                                                            val cur = getCurrentTargetText()
                                                            val lastSeg = cur.substringAfterLast('+').substringAfterLast('-')
                                                            if (lastSeg.isEmpty() || !lastSeg.first().isDigit()) {
                                                                amountError = "请先输入金额数字，再点 (备注)"
                                                            } else {
                                                                amountError = null
                                                                showParenNoteBar = !showParenNoteBar
                                                            }
                                                        }
                                                    } else {
                                                        appendKeypadToken(key)
                                                    }
                                                }
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                when (key) {
                                                    "BACKSPACE" -> Icon(
                                                        imageVector = Icons.AutoMirrored.Filled.Backspace,
                                                        contentDescription = "退格",
                                                        tint = fgColor,
                                                        modifier = Modifier.size(20.dp)
                                                    )
                                                    "PAREN_NOTE" -> Text(
                                                        text = "(备注)",
                                                        fontWeight = FontWeight.Bold,
                                                        fontSize = 13.sp,
                                                        color = fgColor
                                                    )
                                                    "CLEAR" -> Text(
                                                        text = "清空",
                                                        fontWeight = FontWeight.SemiBold,
                                                        fontSize = 13.sp,
                                                        color = fgColor
                                                    )
                                                    else -> Text(
                                                        text = key,
                                                        fontWeight = if (isOp) FontWeight.ExtraBold else FontWeight.Bold,
                                                        fontSize = if (isOp) 20.sp else 18.sp,
                                                        color = fgColor
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Backfill Mode Toggle (补账 - does not alter asset balance)
                    if (selectedType != AccountingType.TRANSFER) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (isBackfill) AmberTertiary.copy(alpha = 0.14f)
                            else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.History,
                                        contentDescription = null,
                                        tint = if (isBackfill) AmberTertiary else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Column {
                                        Text(
                                            text = "补账模式（不扣减账户余额）",
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = if (isBackfill) AmberTertiary else MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = "仅补记账单明细与分类支出统计，不改变资产账户当前余额",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                Switch(
                                    checked = isBackfill,
                                    onCheckedChange = { isBackfill = it },
                                    modifier = Modifier.testTag("accounting_backfill_switch")
                                )
                            }
                        }
                    }

                    // Category Selection (for Expense & Income)
                    if (selectedType != AccountingType.TRANSFER) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "选择分类",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold
                            )
                            TextButton(
                                onClick = { showAddCategoryRow = !showAddCategoryRow },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                modifier = Modifier.testTag("accounting_add_category_btn")
                            ) {
                                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                Text("自定义分类", fontSize = 12.sp)
                            }
                        }

                        AnimatedVisibility(visible = showAddCategoryRow) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        val emojis = listOf("🧋", "🍱", "☕", "🚕", "🛍️", "🎁", "🎮", "📚", "🐶", "💼")
                                        items(emojis) { em ->
                                            FilterChip(
                                                selected = newCategoryEmoji == em,
                                                onClick = { newCategoryEmoji = em },
                                                label = { Text(em) }
                                            )
                                        }
                                    }
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        OutlinedTextField(
                                            value = newCategoryName,
                                            onValueChange = { newCategoryName = it },
                                            placeholder = { Text("输入新分类名，如 奶茶") },
                                            singleLine = true,
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("accounting_new_category_input"),
                                            shape = RoundedCornerShape(10.dp)
                                        )
                                        Button(
                                            onClick = {
                                                val trimmed = newCategoryName.trim()
                                                if (trimmed.isNotEmpty()) {
                                                    onAddCustomCategory(trimmed, newCategoryEmoji, selectedType)
                                                    selectedCategory = trimmed
                                                    newCategoryName = ""
                                                    showAddCategoryRow = false
                                                }
                                            },
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier.testTag("accounting_new_category_confirm")
                                        ) {
                                            Text("添加")
                                        }
                                    }
                                }
                            }
                        }

                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            categories.forEach { cat ->
                                val isSelected = selectedCategory == cat.name
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(
                                            if (isSelected) accentColor.copy(alpha = 0.14f)
                                            else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                                        )
                                        .border(
                                            width = if (isSelected) 1.5.dp else 0.dp,
                                            color = if (isSelected) accentColor else Color.Transparent,
                                            shape = RoundedCornerShape(12.dp)
                                        )
                                        .testTag("accounting_category_${cat.name}")
                                        .clickable { selectedCategory = cat.name }
                                        .padding(horizontal = 12.dp, vertical = 10.dp)
                                ) {
                                    Text(
                                        text = "${cat.emoji} ${cat.name}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                        color = if (isSelected) accentColor else MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    }

                    // Account Selection
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = when {
                                selectedType == AccountingType.TRANSFER -> "转出账户"
                                isAaMode -> "我付款的账户（实付扣款）"
                                else -> "支付 / 收款账户"
                            },
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold
                        )
                        TextButton(
                            onClick = { showAddAccountRow = !showAddAccountRow },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                            modifier = Modifier.testTag("accounting_quick_add_account_btn")
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Text("新增账户", fontSize = 12.sp)
                        }
                    }

                    AnimatedVisibility(visible = showAddAccountRow) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedTextField(
                                    value = newAccountName,
                                    onValueChange = { newAccountName = it },
                                    placeholder = { Text("账户名") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1.2f),
                                    shape = RoundedCornerShape(10.dp)
                                )
                                OutlinedTextField(
                                    value = newAccountBalance,
                                    onValueChange = { newAccountBalance = it.filter { ch -> ch.isDigit() || ch == '.' || ch == '-' } },
                                    placeholder = { Text("初始余额") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(10.dp)
                                )
                                Button(
                                    onClick = {
                                        val clean = newAccountName.trim()
                                        if (clean.isNotEmpty()) {
                                            val cents = AccountingRecord.parseSignedYuanToCents(newAccountBalance) ?: 0L
                                            onQuickAddAccount(clean, AccountingCategories.defaultAccountEmoji(clean), cents)
                                            selectedAccount = clean
                                            newAccountName = ""
                                            newAccountBalance = ""
                                            showAddAccountRow = false
                                        }
                                    },
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Text("创建")
                                }
                            }
                        }
                    }

                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(effectiveAccounts, key = { it.name }) { acc ->
                            FilterChip(
                                selected = selectedAccount == acc.name,
                                onClick = {
                                    selectedAccount = acc.name
                                    if (selectedType == AccountingType.TRANSFER && selectedTargetAccount == acc.name) {
                                        selectedTargetAccount = effectiveAccounts
                                            .firstOrNull { it.name != acc.name }?.name
                                            ?: acc.name
                                    }
                                },
                                label = { Text("${acc.emoji} ${acc.name}") },
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.testTag("accounting_account_${acc.name}")
                            )
                        }
                    }

                    if (selectedType == AccountingType.TRANSFER || isAaMode) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = if (isAaMode) Icons.Default.Group else Icons.Default.SwapHoriz,
                                contentDescription = null,
                                tint = if (isAaMode) TealSecondary else IndigoPrimary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = if (isAaMode) "对方转回至收款账户（收回入账）" else "转入目标账户",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = if (isAaMode) TealSecondary else IndigoPrimary
                            )
                        }
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(effectiveAccounts, key = { "target_${it.name}" }) { acc ->
                                FilterChip(
                                    selected = selectedTargetAccount == acc.name,
                                    onClick = { selectedTargetAccount = acc.name },
                                    label = { Text("${acc.emoji} ${acc.name}") },
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.testTag(
                                        if (isAaMode) "accounting_aa_receive_account_${acc.name}"
                                        else "accounting_target_account_${acc.name}"
                                    )
                                )
                            }
                        }
                    }

                    // Date Selector
                    Text(
                        text = "记账日期",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val todayStr = FileHelper.getTodayDateString()
                        val yesterdayCal = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -1) }
                        val yesterdayStr = String.format(
                            Locale.US,
                            "%04d-%02d-%02d",
                            yesterdayCal.get(Calendar.YEAR),
                            yesterdayCal.get(Calendar.MONTH) + 1,
                            yesterdayCal.get(Calendar.DAY_OF_MONTH)
                        )

                        FilterChip(
                            selected = dateString == todayStr,
                            onClick = { dateString = todayStr },
                            label = { Text("今天") }
                        )
                        FilterChip(
                            selected = dateString == yesterdayStr,
                            onClick = { dateString = yesterdayStr },
                            label = { Text("昨天") }
                        )
                        OutlinedButton(
                            onClick = {
                                val cal = Calendar.getInstance()
                                val parts = dateString.split("-")
                                if (parts.size == 3) {
                                    cal.set(
                                        parts[0].toIntOrNull() ?: cal.get(Calendar.YEAR),
                                        (parts[1].toIntOrNull() ?: (cal.get(Calendar.MONTH) + 1)) - 1,
                                        parts[2].toIntOrNull() ?: cal.get(Calendar.DAY_OF_MONTH)
                                    )
                                }
                                DatePickerDialog(
                                    context,
                                    { _, y, m, d ->
                                        dateString = String.format(Locale.US, "%04d-%02d-%02d", y, m + 1, d)
                                    },
                                    cal.get(Calendar.YEAR),
                                    cal.get(Calendar.MONTH),
                                    cal.get(Calendar.DAY_OF_MONTH)
                                ).show()
                            },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.CalendarToday, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(dateString)
                        }
                    }

                    // Global Note Input
                    OutlinedTextField(
                        value = noteText,
                        onValueChange = { noteText = it },
                        label = { Text("整单补充备注 (可选)") },
                        placeholder = { Text("例如：和朋友聚餐") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("accounting_note_input"),
                        shape = RoundedCornerShape(14.dp)
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Action buttons
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("取消")
                    }
                    Button(
                        onClick = {
                            val baseTs = record?.timestamp ?: System.currentTimeMillis()
                            val globalNote = noteText.trim()
                            val effectiveBackfill = if (selectedType == AccountingType.TRANSFER) false else isBackfill

                            if (selectedType == AccountingType.EXPENSE && isAaMode) {
                                val paidCents = parsedAaPaid
                                if (paidCents == null || paidCents <= 0L) {
                                    amountError = "请输入大于 0 的我实付总额"
                                    return@Button
                                }
                                val receivedCents = parsedAaReceived
                                if (receivedCents == null || receivedCents < 0L) {
                                    amountError = "请输入有效的对方转回金额（不填默认为 0）"
                                    return@Button
                                }
                                if (receivedCents > paidCents) {
                                    amountError = "他人转回金额不能大于您实付总额"
                                    return@Button
                                }
                                val netCents = paidCents - receivedCents
                                val aaRecord = AccountingRecord(
                                    id = record?.id ?: 0L,
                                    type = AccountingType.EXPENSE.name,
                                    amountCents = netCents,
                                    category = selectedCategory,
                                    account = selectedAccount,
                                    targetAccount = selectedTargetAccount.ifBlank { selectedAccount },
                                    note = globalNote,
                                    dateString = dateString,
                                    timestamp = baseTs,
                                    isBackfill = effectiveBackfill,
                                    isAaMode = true,
                                    aaTotalPaidCents = paidCents,
                                    aaReceivedCents = receivedCents
                                )
                                onSaveRecords(listOf(aaRecord))
                                return@Button
                            }

                            val parsed = AmountExpressionParser.parse(amountText)
                            if (!parsed.isValid) {
                                amountError = parsed.errorMessage ?: "请输入大于 0 的有效金额"
                                return@Button
                            }
                            if (selectedType == AccountingType.TRANSFER && selectedAccount == selectedTargetAccount) {
                                amountError = "转出账户与转入账户不能相同"
                                return@Button
                            }

                            val recordsToSave = if (record == null && parsed.isMultiAddSplit && selectedType != AccountingType.TRANSFER) {
                                parsed.splitItems.mapIndexed { idx, term ->
                                    val resolvedNote = when {
                                        term.itemNote.isNotBlank() && globalNote.isNotBlank() -> "${term.itemNote} · $globalNote"
                                        term.itemNote.isNotBlank() -> term.itemNote
                                        globalNote.isNotBlank() -> globalNote
                                        else -> "拆账 ${idx + 1}/${parsed.splitItems.size}"
                                    }
                                    AccountingRecord(
                                        id = 0L,
                                        type = selectedType.name,
                                        amountCents = term.amountCents,
                                        category = selectedCategory,
                                        account = selectedAccount,
                                        targetAccount = "",
                                        note = resolvedNote,
                                        dateString = dateString,
                                        timestamp = baseTs + idx,
                                        isBackfill = effectiveBackfill
                                    )
                                }
                            } else {
                                val singleParsedNote = parsed.splitItems.firstOrNull()?.itemNote.orEmpty()
                                val resolvedNote = when {
                                    singleParsedNote.isNotBlank() && globalNote.isNotBlank() -> "$singleParsedNote · $globalNote"
                                    singleParsedNote.isNotBlank() -> singleParsedNote
                                    else -> globalNote
                                }
                                listOf(
                                    AccountingRecord(
                                        id = record?.id ?: 0L,
                                        type = selectedType.name,
                                        amountCents = parsed.totalCents,
                                        category = if (selectedType == AccountingType.TRANSFER) "账户转账" else selectedCategory,
                                        account = selectedAccount,
                                        targetAccount = if (selectedType == AccountingType.TRANSFER) selectedTargetAccount else "",
                                        note = resolvedNote,
                                        dateString = dateString,
                                        timestamp = baseTs,
                                        isBackfill = effectiveBackfill,
                                        isAaMode = false,
                                        aaTotalPaidCents = 0L,
                                        aaReceivedCents = 0L
                                    )
                                )
                            }
                            onSaveRecords(recordsToSave)
                        },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("accounting_save_button"),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = accentColor)
                    ) {
                        val splitCount = if (!isAaMode && record == null && parsedExpression?.isValid == true &&
                            parsedExpression.isMultiAddSplit && selectedType != AccountingType.TRANSFER
                        ) {
                            parsedExpression.splitItems.size
                        } else 1
                        Text(
                            text = when {
                                isAaMode && selectedType == AccountingType.EXPENSE -> "保存 AA 支出"
                                splitCount > 1 -> "拆成 $splitCount 笔保存"
                                isBackfill && selectedType != AccountingType.TRANSFER -> "保存补账"
                                else -> "保存记录"
                            },
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}
