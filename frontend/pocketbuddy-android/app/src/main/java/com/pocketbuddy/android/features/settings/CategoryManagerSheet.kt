package com.pocketbuddy.android.features.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pocketbuddy.android.app.i18n.LocalAppLanguage
import com.pocketbuddy.android.app.i18n.localizedCategoryName
import com.pocketbuddy.android.app.i18n.tr
import com.pocketbuddy.android.app.theme.LocalFinanceColors
import com.pocketbuddy.android.components.CategoryBadge
import com.pocketbuddy.android.components.IconRegistry
import com.pocketbuddy.android.domain.LocalizedNames
import com.pocketbuddy.android.domain.model.CategoryEntity
import com.pocketbuddy.android.domain.model.TransactionType

/**
 * Full Category Manager Sheet (UC-09: Create, Customize icon/color/name, and Delete custom categories).
 * Uses PocketBuddy Design System v2 (#FFFFFF sheet, Sticky Header/Footer, calm Forest-Sage palette).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CategoryManagerSheet(
    categories: List<CategoryEntity>,
    onDismiss: () -> Unit,
    onSaveCategory: (
        existing: CategoryEntity?,
        name: String,
        type: TransactionType,
        iconKey: String,
        colorHex: Long
    ) -> Unit,
    onDeleteCategory: (CategoryEntity) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val financeColors = LocalFinanceColors.current
    val lang = LocalAppLanguage.current

    var selectedType by remember { mutableStateOf(TransactionType.EXPENSE) }
    var isEditing by remember { mutableStateOf(false) }
    var editingCategory by remember { mutableStateOf<CategoryEntity?>(null) }

    var draftName by remember { mutableStateOf("") }
    var draftIconKey by remember { mutableStateOf(IconRegistry.selectableCategoryIcons.first().first) }
    var draftColorHex by remember { mutableLongStateOf(IconRegistry.selectableColors.first()) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    val openCreateForm: () -> Unit = {
        editingCategory = null
        draftName = ""
        draftIconKey = if (selectedType == TransactionType.EXPENSE) "shopping_bag" else "work"
        draftColorHex = IconRegistry.selectableColors[categories.size % IconRegistry.selectableColors.size]
        isEditing = true
    }

    val openEditForm: (CategoryEntity) -> Unit = { cat ->
        editingCategory = cat
        selectedType = cat.type
        draftName = LocalizedNames.categoryName(cat.name, lang)
        draftIconKey = cat.iconKey
        draftColorHex = cat.colorHex
        isEditing = true
    }

    val listScroll = rememberScrollState()
    val formScroll = rememberScrollState()

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        dragHandle = {
            BottomSheetDefaults.DragHandle(color = MaterialTheme.colorScheme.outlineVariant)
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (!isEditing) Modifier.fillMaxHeight(0.86f) else Modifier)
                .navigationBarsPadding()
                .imePadding()
        ) {
            // Sticky Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = if (isEditing) 8.dp else 20.dp, end = 10.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (isEditing) {
                    IconButton(onClick = { isEditing = false }) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = tr("Quay lại danh sách", "Back to list")
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = when {
                            !isEditing -> tr("Quản lý danh mục", "Manage categories")
                            editingCategory == null -> tr("Thêm danh mục mới", "Add category")
                            else -> tr("Tùy chỉnh danh mục", "Customize category")
                        },
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (!isEditing) {
                            tr(
                                "Chạm vào danh mục bất kỳ để sửa tên, biểu tượng hoặc màu sắc",
                                "Tap any category to edit its name, icon, or color"
                            )
                        } else {
                            if (selectedType == TransactionType.EXPENSE) {
                                tr("Danh mục Chi tiêu", "Expense category")
                            } else {
                                tr("Danh mục Thu nhập", "Income category")
                            }
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (isEditing && editingCategory != null && !editingCategory!!.isDefault) {
                    IconButton(onClick = { showDeleteConfirm = true }) {
                        Icon(
                            imageVector = Icons.Rounded.Delete,
                            contentDescription = tr("Xóa danh mục", "Delete category"),
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                }
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = tr("Đóng", "Close"),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (!isEditing) {
                // Mode 1: Category List View
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 6.dp)
                ) {
                    // Clean 2-pill Type Switcher
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(4.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            listOf(
                                TransactionType.EXPENSE to tr("Chi tiêu", "Expense"),
                                TransactionType.INCOME to tr("Thu nhập", "Income")
                            ).forEach { (txType, label) ->
                                val active = selectedType == txType
                                val activeBg = if (txType == TransactionType.INCOME) {
                                    financeColors.incomeContainer
                                } else {
                                    financeColors.expenseContainer
                                }
                                val activeText = if (txType == TransactionType.INCOME) {
                                    financeColors.income
                                } else {
                                    financeColors.expense
                                }
                                Surface(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(11.dp))
                                        .clickable { selectedType = txType },
                                    shape = RoundedCornerShape(11.dp),
                                    color = if (active) activeBg else Color.Transparent,
                                    border = if (active) BorderStroke(1.dp, activeText.copy(alpha = 0.35f)) else null
                                ) {
                                    Box(
                                        modifier = Modifier.padding(vertical = 9.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = label,
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                            color = if (active) activeText else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                if (listScroll.canScrollBackward) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }

                val filteredCats = remember(categories, selectedType) {
                    categories
                        .filter { it.type == selectedType }
                        .sortedBy { it.isDefault } // Custom user categories first for immediate visibility
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .verticalScroll(listScroll)
                        .padding(horizontal = 20.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    filteredCats.forEach { cat ->
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .clickable { openEditForm(cat) },
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                CategoryBadge(
                                    iconKey = cat.iconKey,
                                    colorHex = cat.colorHex,
                                    size = 36.dp
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Row(
                                    modifier = Modifier.weight(1f),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = localizedCategoryName(cat.name),
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    if (!cat.isDefault) {
                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = MaterialTheme.colorScheme.primaryContainer
                                        ) {
                                            Text(
                                                text = tr("Tự tạo", "Custom"),
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                }
                                Icon(
                                    imageVector = Icons.Rounded.Edit,
                                    contentDescription = tr("Chỉnh sửa", "Edit"),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                }

                if (listScroll.canScrollForward) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }

                // Sticky CTA Footer
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 10.dp)
                ) {
                    Button(
                        onClick = openCreateForm,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (selectedType == TransactionType.EXPENSE) {
                                tr("Thêm danh mục chi tiêu", "Add expense category")
                            } else {
                                tr("Thêm danh mục thu nhập", "Add income category")
                            },
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            } else {
                // Mode 2: Add / Customize Category Form
                if (formScroll.canScrollBackward) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .verticalScroll(formScroll)
                        .padding(horizontal = 20.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // Live Preview Banner
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CategoryBadge(
                                iconKey = draftIconKey,
                                colorHex = draftColorHex,
                                size = 46.dp
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text(
                                    text = draftName.trim().ifBlank { tr("Xem trước danh mục", "Category preview") },
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = if (draftName.isBlank()) {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    }
                                )
                                Text(
                                    text = if (selectedType == TransactionType.EXPENSE) {
                                        tr("Chi tiêu", "Expense")
                                    } else {
                                        tr("Thu nhập", "Income")
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    // 1. Category Name
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = tr("Tên danh mục", "Category name"),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        OutlinedTextField(
                            value = draftName,
                            onValueChange = { draftName = it.take(30) },
                            placeholder = {
                                Text(tr("VD: Thú cưng, Thể thao, Freelance...", "e.g., Pets, Fitness, Freelance..."))
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = MaterialTheme.colorScheme.surface,
                                unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                                unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    // 2. Curated 12-Color Palette Grid (2 rows x 6 circles)
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = tr("Màu biểu tượng", "Badge color"),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        IconRegistry.selectableColors.chunked(6).forEach { colorRow ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                colorRow.forEach { hex ->
                                    val selected = draftColorHex == hex
                                    Box(
                                        modifier = Modifier
                                            .size(44.dp)
                                            .clip(CircleShape)
                                            .background(Color(hex))
                                            .then(
                                                if (selected) {
                                                    Modifier.border(2.5.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
                                                } else Modifier
                                            )
                                            .clickable { draftColorHex = hex },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (selected) {
                                            Icon(
                                                imageVector = Icons.Rounded.Check,
                                                contentDescription = tr("Đã chọn màu", "Selected color"),
                                                tint = Color.White,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // 3. 5-Column Visual Icon Grid (all 15 selectable icons)
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = tr("Biểu tượng", "Icon"),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        IconRegistry.selectableCategoryIcons.chunked(5).forEach { iconRow ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                iconRow.forEach { (key, _) ->
                                    val selected = draftIconKey == key
                                    Surface(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(50.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .clickable { draftIconKey = key },
                                        shape = RoundedCornerShape(12.dp),
                                        color = if (selected) {
                                            Color(draftColorHex).copy(alpha = 0.16f)
                                        } else {
                                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                                        },
                                        border = BorderStroke(
                                            width = if (selected) 1.5.dp else 1.dp,
                                            color = if (selected) Color(draftColorHex) else MaterialTheme.colorScheme.outlineVariant
                                        )
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = IconRegistry.resolve(key),
                                                contentDescription = IconRegistry.iconLabel(key, lang),
                                                tint = if (selected) Color(draftColorHex) else MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(22.dp)
                                            )
                                        }
                                    }
                                }
                                repeat(5 - iconRow.size) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))
                }

                if (formScroll.canScrollForward) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }

                // Sticky Save CTA
                val canSaveCat = draftName.trim().isNotEmpty()
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 10.dp)
                ) {
                    Button(
                        onClick = {
                            if (canSaveCat) {
                                onSaveCategory(
                                    editingCategory,
                                    draftName.trim(),
                                    selectedType,
                                    draftIconKey,
                                    draftColorHex
                                )
                                isEditing = false
                            }
                        },
                        enabled = canSaveCat,
                        shape = RoundedCornerShape(16.dp),
                        border = if (!canSaveCat) BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant) else null,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                            disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                            disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                    ) {
                        Text(
                            text = if (editingCategory == null) tr("Lưu danh mục mới", "Save category") else tr("Lưu thay đổi", "Save changes"),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }

    if (showDeleteConfirm && editingCategory != null) {
        val catToDelete = editingCategory!!
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text(tr("Xóa danh mục \"${catToDelete.name}\"?", "Delete \"${catToDelete.name}\"?")) },
            text = {
                Text(
                    tr(
                        "Danh mục tự tạo này sẽ bị xóa khỏi danh sách chọn. Các giao dịch cũ đã lưu vẫn được giữ nguyên.",
                        "This custom category will be removed from pickers. Existing transactions will remain untouched."
                    )
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteCategory(catToDelete)
                        showDeleteConfirm = false
                        isEditing = false
                    }
                ) {
                    Text(tr("Xóa", "Delete"), color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text(tr("Hủy", "Cancel"))
                }
            }
        )
    }
}
