package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Backspace
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.ui.theme.IndigoPrimary
import com.example.ui.theme.TealSecondary

@Composable
fun LockScreen(
    title: String = "隐私密码锁",
    subtitle: String = "请输入 4-16 位数字或字符密码以解锁",
    passwordHint: String = "",
    expectedLength: Int = 0,
    preferFullKeyboard: Boolean = false,
    onVerify: (String) -> Boolean,
    onDismiss: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    var enteredPin by remember { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var showHint by remember { mutableStateOf(false) }
    var useTextKeyboard by remember { mutableStateOf(preferFullKeyboard) }
    var showPlainPassword by remember { mutableStateOf(false) }

    val maxInputLength = 16

    fun submitPin(candidate: String) {
        if (candidate.isEmpty()) {
            errorMessage = "请输入密码"
            return
        }
        val success = onVerify(candidate)
        if (!success) {
            errorMessage = "密码错误，请重新输入"
            enteredPin = ""
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFF0F172A),
                        Color(0xFF1E1B4B),
                        Color(0xFF090D16)
                    )
                )
            )
            .statusBarsPadding()
            .navigationBarsPadding(),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            // Lock Icon
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(CircleShape)
                    .background(IndigoPrimary.copy(alpha = 0.2f))
                    .border(2.dp, IndigoPrimary.copy(alpha = 0.6f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Lock,
                    contentDescription = "隐私锁",
                    tint = Color.White,
                    modifier = Modifier.size(30.dp)
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            Text(
                text = title,
                style = MaterialTheme.typography.headlineSmall,
                color = Color.White,
                fontWeight = FontWeight.Bold
            )

            Spacer(modifier = Modifier.height(4.dp))

            val dynamicSubtitle = if (expectedLength > 0) {
                "请输入您设置的 $expectedLength 位隐私密码"
            } else {
                subtitle
            }

            Text(
                text = dynamicSubtitle,
                style = MaterialTheme.typography.bodySmall,
                color = Color(0xFF94A3B8),
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(16.dp))

            if (useTextKeyboard) {
                // Full character password field (supports letters, symbols, any length up to 16)
                OutlinedTextField(
                    value = enteredPin,
                    onValueChange = { value ->
                        if (value.length <= maxInputLength) {
                            enteredPin = value
                            errorMessage = null
                        }
                    },
                    label = { Text("输入密码", color = Color(0xFFCBD5E1)) },
                    singleLine = true,
                    visualTransformation = if (showPlainPassword) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Password,
                        imeAction = ImeAction.Done
                    ),
                    keyboardActions = KeyboardActions(
                        onDone = { submitPin(enteredPin) }
                    ),
                    trailingIcon = {
                        IconButton(onClick = { showPlainPassword = !showPlainPassword }) {
                            Icon(
                                imageVector = if (showPlainPassword) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                contentDescription = "显示或隐藏密码",
                                tint = Color(0xFFCBD5E1)
                            )
                        }
                    },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        focusedBorderColor = TealSecondary,
                        unfocusedBorderColor = Color(0xFF475569),
                        cursorColor = TealSecondary
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth(0.9f)
                        .testTag("lock_screen_text_input")
                )

                Spacer(modifier = Modifier.height(14.dp))

                Button(
                    onClick = { submitPin(enteredPin) },
                    modifier = Modifier
                        .fillMaxWidth(0.9f)
                        .height(50.dp)
                        .testTag("lock_screen_confirm_button"),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = TealSecondary)
                ) {
                    Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("确认解锁", fontWeight = FontWeight.Bold)
                }
            } else {
                // Variable-length PIN Dots Indicator (adapts to 4, 6, 8... up to 16 digits)
                val visibleDots = when {
                    expectedLength in 4..12 -> maxOf(expectedLength, enteredPin.length.coerceAtMost(12))
                    else -> maxOf(6, enteredPin.length.coerceAtMost(12))
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.testTag("lock_screen_pin_dots")
                ) {
                    for (i in 0 until visibleDots) {
                        val isFilled = i < enteredPin.length
                        Box(
                            modifier = Modifier
                                .size(if (visibleDots > 8) 12.dp else 14.dp)
                                .clip(CircleShape)
                                .background(
                                    if (isFilled) TealSecondary else Color.Transparent
                                )
                                .border(
                                    width = 2.dp,
                                    color = if (isFilled) TealSecondary else Color(0xFF64748B),
                                    shape = CircleShape
                                )
                        )
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                Text(
                    text = if (enteredPin.isEmpty()) "支持 4~16 位密码，输完自动解锁或点击确认" else "已输入 ${enteredPin.length} 位",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(0xFF94A3B8)
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Error message
            if (errorMessage != null) {
                Text(
                    text = errorMessage ?: "",
                    color = Color(0xFFF87171),
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium
                )
            } else {
                Spacer(modifier = Modifier.height(16.dp))
            }

            if (!useTextKeyboard) {
                Spacer(modifier = Modifier.height(6.dp))

                // Numeric Keypad (1-9, DEL, 0, OK)
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    val rows = listOf(
                        listOf("1", "2", "3"),
                        listOf("4", "5", "6"),
                        listOf("7", "8", "9"),
                        listOf("DEL", "0", "OK")
                    )

                    for (row in rows) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            for (key in row) {
                                when (key) {
                                    "DEL" -> {
                                        IconButton(
                                            onClick = {
                                                if (enteredPin.isNotEmpty()) {
                                                    enteredPin = enteredPin.dropLast(1)
                                                    errorMessage = null
                                                }
                                            },
                                            modifier = Modifier
                                                .testTag("lock_key_del")
                                                .size(62.dp)
                                                .clip(CircleShape)
                                                .background(Color(0xFF1E293B).copy(alpha = 0.65f))
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Backspace,
                                                contentDescription = "删除一位",
                                                tint = Color.White
                                            )
                                        }
                                    }
                                    "OK" -> {
                                        Box(
                                            modifier = Modifier
                                                .testTag("lock_screen_confirm_button")
                                                .size(62.dp)
                                                .clip(CircleShape)
                                                .background(
                                                    if (enteredPin.length >= 4) TealSecondary else Color(0xFF1E293B).copy(alpha = 0.65f)
                                                )
                                                .clickable {
                                                    submitPin(enteredPin)
                                                },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = "确认",
                                                style = MaterialTheme.typography.titleSmall,
                                                color = Color.White,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                    else -> {
                                        Box(
                                            modifier = Modifier
                                                .testTag("lock_key_$key")
                                                .size(62.dp)
                                                .clip(CircleShape)
                                                .background(Color(0xFF1E293B))
                                                .clickable {
                                                    if (enteredPin.length < maxInputLength) {
                                                        val newPin = enteredPin + key
                                                        enteredPin = newPin
                                                        errorMessage = null

                                                        // Only auto-unlock when verification succeeds!
                                                        // Never reject early at 4 digits so 6/8/12-digit PINs work seamlessly.
                                                        if (newPin.length >= 4) {
                                                            val verified = onVerify(newPin)
                                                            if (!verified && expectedLength in 4..maxInputLength && newPin.length == expectedLength) {
                                                                errorMessage = "密码错误，请重新输入"
                                                                enteredPin = ""
                                                            }
                                                        }
                                                    }
                                                },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = key,
                                                style = MaterialTheme.typography.headlineSmall,
                                                color = Color.White,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Secondary actions: Password hint, Full keyboard switch, Optional cancel (for DIARY_ONLY prompt)
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(
                    onClick = { showHint = !showHint },
                    modifier = Modifier.testTag("lock_screen_hint_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Visibility,
                        contentDescription = null,
                        tint = if (showHint) TealSecondary else Color(0xFF94A3B8),
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = if (showHint) "隐藏提示" else "密码提示",
                        color = if (showHint) TealSecondary else Color(0xFF94A3B8)
                    )
                }

                TextButton(
                    onClick = {
                        useTextKeyboard = !useTextKeyboard
                        errorMessage = null
                    },
                    modifier = Modifier.testTag("lock_screen_keyboard_toggle")
                ) {
                    Icon(
                        imageVector = Icons.Default.Keyboard,
                        contentDescription = null,
                        tint = Color(0xFF94A3B8),
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = if (useTextKeyboard) "数字键盘" else "字符键盘",
                        color = Color(0xFF94A3B8)
                    )
                }

                if (onDismiss != null) {
                    TextButton(onClick = onDismiss) {
                        Text("取消", color = Color(0xFF94A3B8))
                    }
                }
            }

            // Hint display
            AnimatedVisibility(visible = showHint) {
                Card(
                    modifier = Modifier
                        .fillMaxWidth(0.88f)
                        .padding(top = 6.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF1E293B)),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(
                        text = if (passwordHint.isNotBlank()) "密码提示：$passwordHint" else "未设置密码提示",
                        color = Color(0xFFE2E8F0),
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}
