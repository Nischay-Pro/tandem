package app.tandemforactual.ui.design.icons

import androidx.compose.ui.graphics.vector.ImageVector
import com.composables.icons.lucide.Folder
import com.composables.icons.lucide.Landmark
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Receipt
import com.composables.icons.lucide.Store
import com.composables.icons.lucide.Tags

/** The one icon for each thing people pick or look at, so a payee, category, group, account or transaction looks the same everywhere. */
internal object ConceptIcons {
    val payee: ImageVector get() = Lucide.Store
    val category: ImageVector get() = Lucide.Tags
    val categoryGroup: ImageVector get() = Lucide.Folder
    val account: ImageVector get() = Lucide.Landmark
    val transaction: ImageVector get() = Lucide.Receipt
}
