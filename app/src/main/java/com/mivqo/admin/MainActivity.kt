package com.mivqo.admin

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Logout
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

private val MivqoGreen = Color(0xFF16834A)
private val DeepGreen = Color(0xFF14251C)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MivqoTheme { MivqoApp() } }
    }
}

@Composable
private fun MivqoTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = lightColorScheme(primary = MivqoGreen, onPrimary = Color.White, secondary = DeepGreen, background = Color(0xFFF6F8F6), surface = Color.White),
        content = content
    )
}

@Composable
private fun MivqoApp() {
    val context = LocalContext.current
    val api = remember { SupabaseApi(SessionStore(context)) }
    val scope = rememberCoroutineScope()
    var page by remember { mutableStateOf("welcome") }
    var pendingWorkspace by remember { mutableStateOf("admin") }
    var session by remember { mutableStateOf<AdminSession?>(null) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    var products by remember { mutableStateOf(emptyList<JSONObject>()) }
    var orders by remember { mutableStateOf(emptyList<JSONObject>()) }
    var categories by remember { mutableStateOf(emptyList<JSONObject>()) }
    var visitsCount by remember { mutableIntStateOf(0) }
    var editorProduct by remember { mutableStateOf<JSONObject?>(null) }
    var showEditor by remember { mutableStateOf(false) }
    var showCategoryDialog by remember { mutableStateOf(false) }
    var selectedOrder by remember { mutableStateOf<JSONObject?>(null) }

    fun loadData() {
        scope.launch {
            busy = true
            error = ""
            try {
                products = jsonObjects(api.products())
                orders = jsonObjects(api.orders())
                categories = jsonObjects(api.categories())
                visitsCount = api.visits().length()
            } catch (e: Exception) { error = e.message ?: "Unable to load data" }
            busy = false
        }
    }

    fun chooseWorkspace(workspace: String) {
        pendingWorkspace = workspace
        if (session == null) page = "login" else {
            page = workspace
            loadData()
        }
    }

    LaunchedEffect(Unit) {
        busy = true
        session = api.restoreSession()
        busy = false
    }

    if (showEditor) {
        ProductEditorDialog(
            product = editorProduct,
            categoryNames = categories.map { it.optString("name") },
            onDismiss = { showEditor = false },
            onSave = { body ->
                scope.launch {
                    busy = true
                    try {
                        val oldId = editorProduct?.optString("id").orEmpty()
                        if (oldId.isBlank()) api.post("/rest/v1/products", body)
                        else api.patch(api.productPath(oldId), body)
                        showEditor = false
                        loadData()
                    } catch (e: Exception) { error = e.message ?: "Could not save product" }
                    busy = false
                }
            }
        )
    }

    if (showCategoryDialog) {
        var categoryName by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showCategoryDialog = false },
            title = { Text("Add category") },
            text = { OutlinedTextField(categoryName, { categoryName = it }, label = { Text("Category name") }, singleLine = true) },
            confirmButton = {
                TextButton(onClick = {
                    if (categoryName.isNotBlank()) scope.launch {
                        busy = true
                        try {
                            api.post("/rest/v1/categories", JSONObject().put("name", categoryName.trim()))
                            showCategoryDialog = false
                            loadData()
                        } catch (e: Exception) { error = e.message ?: "Could not add category" }
                        busy = false
                    }
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showCategoryDialog = false }) { Text("Cancel") } }
        )
    }

    if (selectedOrder != null) {
        OrderDetailDialog(
            order = selectedOrder!!,
            onDismiss = { selectedOrder = null },
            onStatus = { status ->
                val id = selectedOrder!!.optString("id")
                scope.launch {
                    busy = true
                    try {
                        api.patch(api.orderPath(id), JSONObject().put("order_status", status))
                        selectedOrder = null
                        loadData()
                    } catch (e: Exception) { error = e.message ?: "Could not update order" }
                    busy = false
                }
            },
            onWhatsApp = { message ->
                val phone = selectedOrder!!.optString("customer_phone").filter { it.isDigit() }
                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/$phone?text=" + Uri.encode(message))))
            },
            onDelete = {
                val id = selectedOrder!!.optString("id")
                scope.launch {
                    busy = true
                    try { api.delete(api.orderPath(id)); selectedOrder = null; loadData() }
                    catch (e: Exception) { error = e.message ?: "Could not delete order" }
                    busy = false
                }
            }
        )
    }

    when (page) {
        "welcome" -> WelcomeScreen(busy, session != null, { chooseWorkspace("admin") }, { chooseWorkspace("orders") })
        "login" -> LoginScreen(busy, error, { page = "welcome"; error = "" }) { email, password ->
            scope.launch {
                busy = true
                error = ""
                try {
                    session = api.signIn(email.trim(), password)
                    page = pendingWorkspace
                    loadData()
                } catch (e: Exception) { error = e.message ?: "Login failed" }
                busy = false
            }
        }
        "admin" -> AdminScreen(
            products, orders, visitsCount, categories, busy, error,
            { loadData() }, { page = "welcome"; error = "" },
            { scope.launch { api.signOut(); session = null; page = "welcome" } },
            { page = "products" }, { showCategoryDialog = true },
            { editorProduct = it; showEditor = true }, { editorProduct = null; showEditor = true }
        )
        "products" -> ProductListScreen(
            products, busy, error, { page = "admin" }, { editorProduct = null; showEditor = true },
            { editorProduct = it; showEditor = true },
            { product ->
                scope.launch {
                    try {
                        api.patch(api.productPath(product.optString("id")), JSONObject().put("is_sold_out", !product.optBoolean("is_sold_out")))
                        loadData()
                    } catch (e: Exception) { error = e.message ?: "Could not update product" }
                }
            },
            { product ->
                scope.launch {
                    try { api.delete(api.productPath(product.optString("id"))); loadData() }
                    catch (e: Exception) { error = e.message ?: "Could not delete product" }
                }
            }
        )
        "orders" -> OrdersScreen(orders, busy, error, { page = "welcome" }, { selectedOrder = it }, { loadData() })
    }
}

@Composable
private fun WelcomeScreen(busy: Boolean, signedIn: Boolean, onAdmin: () -> Unit, onOrders: () -> Unit) {
    Column(Modifier.fillMaxSize().background(DeepGreen).padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Text("MIVQO®", color = Color.White, style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Black)
        Text("MORE THAN JUST SHOPPING", color = Color(0xFFB9CBBF), style = MaterialTheme.typography.labelMedium)
        Spacer(Modifier.height(42.dp))
        Text(if (signedIn) "Welcome back!" else "Welcome to MIVQO", color = Color.White, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Text("Choose your workspace", color = Color(0xFFB9CBBF), modifier = Modifier.padding(top = 8.dp, bottom = 24.dp))
        WorkspaceCard("Admin Dashboard", "Complete store management", "▦", onAdmin)
        Spacer(Modifier.height(14.dp))
        WorkspaceCard("Order Dashboard", "Manage and track customer orders", "▣", onOrders)
        if (busy) { Spacer(Modifier.height(20.dp)); CircularProgressIndicator(color = Color.White) }
        Spacer(Modifier.height(38.dp))
        Text("MIVQO ADMIN APPLICATION", color = Color(0xFFB9CBBF), style = MaterialTheme.typography.labelSmall)
    }
}

@Composable
private fun WorkspaceCard(title: String, subtitle: String, symbol: String, onClick: () -> Unit) {
    Card(Modifier.fillMaxWidth().clickable { onClick() }, shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = Color.White)) {
        Row(Modifier.padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
            Surface(color = Color(0xFFE5F2E9), shape = RoundedCornerShape(13.dp), modifier = Modifier.size(52.dp)) {
                Box(contentAlignment = Alignment.Center) { Text(symbol, color = MivqoGreen, style = MaterialTheme.typography.headlineMedium) }
            }
            Column(Modifier.weight(1f).padding(start = 14.dp)) {
                Text(title, fontWeight = FontWeight.Bold, color = DeepGreen)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = Color.Gray)
            }
            Text("›", color = MivqoGreen, style = MaterialTheme.typography.headlineLarge)
        }
    }
}

@Composable
private fun LoginScreen(busy: Boolean, error: String, onBack: () -> Unit, onLogin: (String, String) -> Unit) {
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    Column(Modifier.fillMaxSize().background(Color(0xFFF6F8F6)).padding(24.dp), verticalArrangement = Arrangement.Center) {
        TextButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, null); Text("Back") }
        Text("MIVQO®", color = MivqoGreen, style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Black)
        Text("Admin sign in", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 24.dp, bottom = 6.dp))
        Text("Use the same login as your existing MIVQO admin dashboard.", color = Color.Gray)
        Spacer(Modifier.height(24.dp))
        OutlinedTextField(email, { email = it }, label = { Text("Email") }, singleLine = true, modifier = Modifier.fillMaxWidth(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email))
        Spacer(Modifier.height(12.dp))
        OutlinedTextField(password, { password = it }, label = { Text("Password") }, singleLine = true, modifier = Modifier.fillMaxWidth(), visualTransformation = PasswordVisualTransformation())
        if (error.isNotBlank()) Text(error, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(top = 12.dp))
        Spacer(Modifier.height(20.dp))
        Button(onClick = { onLogin(email, password) }, enabled = !busy && email.isNotBlank() && password.isNotBlank(), modifier = Modifier.fillMaxWidth().height(52.dp)) {
            if (busy) CircularProgressIndicator(Modifier.size(20.dp), color = Color.White, strokeWidth = 2.dp) else Text("Login")
        }
    }
}

@Composable
private fun AdminScreen(
    products: List<JSONObject>, orders: List<JSONObject>, visits: Int, categories: List<JSONObject>,
    busy: Boolean, error: String, onRefresh: () -> Unit, onBack: () -> Unit, onLogout: () -> Unit,
    onProducts: () -> Unit, onCategories: () -> Unit, onEdit: (JSONObject) -> Unit, onAdd: () -> Unit
) {
    Column(Modifier.fillMaxSize().background(Color(0xFFF6F8F6))) {
        AppHeader("Admin Dashboard", onBack, onLogout)
        LazyColumn(contentPadding = PaddingValues(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            item { Text("Store overview", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold) }
            item { Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { MetricCard("Products", products.size.toString(), Modifier.weight(1f)); MetricCard("Orders", orders.size.toString(), Modifier.weight(1f)) } }
            item { Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { MetricCard("New orders", orders.count { it.optString("order_status") == "new" }.toString(), Modifier.weight(1f)); MetricCard("Page visits", visits.toString(), Modifier.weight(1f)) } }
            item { Button(onClick = onRefresh, modifier = Modifier.fillMaxWidth()) { Text("Refresh data") } }
            item { Text("Management", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold) }
            item { ManagementCard("Products", products.size.toString() + " products", Icons.Default.Inventory2, onProducts) }
            item { ManagementCard("Add new product", "Create a product listing", Icons.Default.Inventory2, onAdd) }
            item { ManagementCard("Categories", categories.size.toString() + " categories", Icons.Default.Inventory2, onCategories) }
            item { Text("Recent products", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) }
            items(products.take(5), key = { it.optString("id") }) { product -> ProductRow(product) { onEdit(product) } }
            if (busy) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
            if (error.isNotBlank()) item { Text(error, color = MaterialTheme.colorScheme.error) }
        }
    }
}

@Composable
private fun ProductListScreen(
    products: List<JSONObject>, busy: Boolean, error: String, onBack: () -> Unit, onAdd: () -> Unit,
    onEdit: (JSONObject) -> Unit, onToggleSoldOut: (JSONObject) -> Unit, onDelete: (JSONObject) -> Unit
) {
    Column(Modifier.fillMaxSize().background(Color(0xFFF6F8F6))) {
        AppHeader("Products", onBack, null)
        LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item { Button(onClick = onAdd, modifier = Modifier.fillMaxWidth()) { Text("+ Add product") } }
            items(products, key = { it.optString("id") }) { product ->
                Card(shape = RoundedCornerShape(14.dp)) {
                    Column(Modifier.fillMaxWidth().padding(14.dp)) {
                        ProductRow(product) { onEdit(product) }
                        Text(if (product.optBoolean("is_sold_out")) "SOLD OUT" else if (product.optBoolean("is_active", true)) "Active" else "Hidden", color = if (product.optBoolean("is_sold_out")) Color.Red else MivqoGreen, style = MaterialTheme.typography.labelMedium)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = { onEdit(product) }, modifier = Modifier.weight(1f)) { Text("Edit") }
                            OutlinedButton(onClick = { onToggleSoldOut(product) }, modifier = Modifier.weight(1f)) { Text(if (product.optBoolean("is_sold_out")) "Restock" else "Sold out") }
                            TextButton(onClick = { onDelete(product) }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
                        }
                    }
                }
            }
            if (busy) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
            if (error.isNotBlank()) item { Text(error, color = MaterialTheme.colorScheme.error) }
        }
    }
}

@Composable
private fun OrdersScreen(orders: List<JSONObject>, busy: Boolean, error: String, onBack: () -> Unit, onOrder: (JSONObject) -> Unit, onRefresh: () -> Unit) {
    Column(Modifier.fillMaxSize().background(Color(0xFFF6F8F6))) {
        AppHeader("Order Dashboard", onBack, null)
        LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item { Button(onClick = onRefresh, modifier = Modifier.fillMaxWidth()) { Text("Refresh orders") } }
            item { Text(orders.size.toString() + " orders", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) }
            items(orders, key = { it.optString("id") }) { order ->
                Card(Modifier.fillMaxWidth().clickable { onOrder(order) }, shape = RoundedCornerShape(14.dp)) {
                    Column(Modifier.padding(14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(order.optString("order_number", "Order"), fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                            StatusPill(order.optString("order_status", "new"))
                        }
                        Text(order.optString("customer_name"), style = MaterialTheme.typography.bodyMedium)
                        Text("₹" + order.optString("total_amount", "0") + " • " + order.optString("payment_method").uppercase(), color = Color.Gray, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            if (orders.isEmpty() && !busy) item { Text("No orders found.", color = Color.Gray) }
            if (busy) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
            if (error.isNotBlank()) item { Text(error, color = MaterialTheme.colorScheme.error) }
        }
    }
}

@Composable
private fun OrderDetailDialog(order: JSONObject, onDismiss: () -> Unit, onStatus: (String) -> Unit, onWhatsApp: (String) -> Unit, onDelete: () -> Unit) {
    val statuses = listOf("new", "confirmed", "processing", "shipped", "out_for_delivery", "delivered", "return_requested", "returned", "cancelled")
    val itemsText = order.optJSONArray("items")?.let { arr -> (0 until arr.length()).joinToString("\n") { i ->
        val item = arr.optJSONObject(i) ?: JSONObject()
        item.optString("name", "Product") + " × " + item.optString("quantity", "1")
    } } ?: "Order items"
    val message = "Hello " + order.optString("customer_name") + ", your MIVQO order " + order.optString("order_number") + " is currently " + order.optString("order_status") + ". Thank you for shopping with MIVQO!"
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(order.optString("order_number", "Order details"), fontWeight = FontWeight.Bold) },
        text = {
            Column(Modifier.heightIn(max = 480.dp).widthIn(max = 420.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                Text(order.optString("customer_name") + " • " + order.optString("customer_phone"))
                Text(order.optString("address_line") + ", " + order.optString("city") + ", " + order.optString("district"))
                Text(itemsText, style = MaterialTheme.typography.bodySmall)
                Text("Total: ₹" + order.optString("total_amount") + " | " + order.optString("payment_method").uppercase(), fontWeight = FontWeight.Bold)
                Text("Update status", fontWeight = FontWeight.Bold)
                statuses.chunked(3).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        row.forEach { status ->
                            OutlinedButton(onClick = { onStatus(status) }, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp), modifier = Modifier.weight(1f)) {
                                Text(status.replace('_', ' '), style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onWhatsApp(message) }) { Text("WhatsApp customer") } },
        dismissButton = {
            Row {
                TextButton(onClick = onDelete) { Text("Delete", color = MaterialTheme.colorScheme.error) }
                TextButton(onClick = onDismiss) { Text("Close") }
            }
        }
    )
}

@Composable
private fun ProductEditorDialog(product: JSONObject?, categoryNames: List<String>, onDismiss: () -> Unit, onSave: (JSONObject) -> Unit) {
    var name by remember(product) { mutableStateOf(product?.optString("name").orEmpty()) }
    var price by remember(product) { mutableStateOf(product?.optString("price").orEmpty()) }
    var image by remember(product) { mutableStateOf(product?.optString("image_url").orEmpty()) }
    var description by remember(product) { mutableStateOf(product?.optString("description").orEmpty()) }
    var category by remember(product) { mutableStateOf(product?.optString("category").orEmpty().ifBlank { categoryNames.firstOrNull().orEmpty() }) }
    var payment by remember(product) { mutableStateOf(product?.optString("payment_mode", "cod") ?: "cod") }
    var returnDays by remember(product) { mutableStateOf(product?.optString("return_days", "6") ?: "6") }
    var active by remember(product) { mutableStateOf(product?.optBoolean("is_active", true) ?: true) }
    var soldOut by remember(product) { mutableStateOf(product?.optBoolean("is_sold_out") ?: false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (product == null) "Add product" else "Edit product") },
        text = {
            Column(Modifier.heightIn(max = 520.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text("Product name") }, singleLine = true)
                OutlinedTextField(price, { price = it }, label = { Text("Price (₹)") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                OutlinedTextField(image, { image = it }, label = { Text("Main image URL") }, singleLine = true)
                OutlinedTextField(description, { description = it }, label = { Text("Description") }, minLines = 2)
                OutlinedTextField(category, { category = it }, label = { Text("Category") }, singleLine = true)
                Text("Payment mode", fontWeight = FontWeight.SemiBold)
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf("cod" to "COD", "upi" to "Prepaid", "both" to "Both").forEach { (value, label) ->
                        FilterChip(selected = payment == value, onClick = { payment = value }, label = { Text(label) })
                    }
                }
                OutlinedTextField(returnDays, { returnDays = it }, label = { Text("Return days") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                Row(verticalAlignment = Alignment.CenterVertically) { Checkbox(active, { active = it }); Text("Active on website") }
                Row(verticalAlignment = Alignment.CenterVertically) { Checkbox(soldOut, { soldOut = it }); Text("Sold out") }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val amount = price.toDoubleOrNull()
                if (name.isNotBlank() && amount != null) {
                    val body = JSONObject().put("name", name.trim()).put("price", amount)
                        .put("description", description).put("category", category)
                        .put("image_url", image.takeIf { it.isNotBlank() } ?: JSONObject.NULL)
                        .put("payment_mode", payment).put("return_available", true)
                        .put("return_days", returnDays.toIntOrNull() ?: 6)
                        .put("is_active", active).put("is_sold_out", soldOut).put("product_type", "own")
                    if (product != null) {
                        body.put("image_urls", product.optJSONArray("image_urls") ?: JSONArray())
                        body.put("variants", product.optJSONObject("variants") ?: JSONObject().put("sizes", JSONArray()).put("colors", JSONArray()))
                        body.put("return_conditions", product.optString("return_conditions").takeIf { it.isNotBlank() } ?: JSONObject.NULL)
                        body.put("seo_title", product.optString("seo_title").takeIf { it.isNotBlank() } ?: JSONObject.NULL)
                        body.put("seo_description", product.optString("seo_description").takeIf { it.isNotBlank() } ?: JSONObject.NULL)
                    } else {
                        body.put("image_urls", JSONArray()).put("variants", JSONObject().put("sizes", JSONArray()).put("colors", JSONArray()))
                    }
                    onSave(body)
                }
            }) { Text("Save product") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun AppHeader(title: String, onBack: () -> Unit, onLogout: (() -> Unit)?) {
    Surface(color = DeepGreen) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, null, tint = Color.White) }
            Text(title, color = Color.White, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            if (onLogout != null) IconButton(onClick = onLogout) { Icon(Icons.Default.Logout, null, tint = Color.White) }
        }
    }
}

@Composable
private fun MetricCard(label: String, value: String, modifier: Modifier = Modifier) {
    Card(modifier, shape = RoundedCornerShape(14.dp)) {
        Column(Modifier.padding(16.dp)) {
            Text(label, color = Color.Gray, style = MaterialTheme.typography.bodySmall)
            Text(value, color = DeepGreen, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun ManagementCard(title: String, subtitle: String, icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit) {
    Card(Modifier.fillMaxWidth().clickable { onClick() }, shape = RoundedCornerShape(14.dp)) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = MivqoGreen, modifier = Modifier.size(28.dp))
            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                Text(title, fontWeight = FontWeight.Bold)
                Text(subtitle, color = Color.Gray, style = MaterialTheme.typography.bodySmall)
            }
            Text("›", color = MivqoGreen, style = MaterialTheme.typography.headlineMedium)
        }
    }
}

@Composable
private fun ProductRow(product: JSONObject, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable { onClick() }, verticalAlignment = Alignment.CenterVertically) {
        Surface(color = Color(0xFFE5F2E9), shape = RoundedCornerShape(10.dp), modifier = Modifier.size(42.dp)) {
            Box(contentAlignment = Alignment.Center) { Icon(Icons.Default.Inventory2, null, tint = MivqoGreen) }
        }
        Column(Modifier.weight(1f).padding(start = 12.dp)) {
            Text(product.optString("name", "Product"), fontWeight = FontWeight.SemiBold, maxLines = 2)
            Text("₹" + product.optString("price", "0") + " • " + product.optString("category"), color = Color.Gray, style = MaterialTheme.typography.bodySmall)
        }
        if (product.optBoolean("is_sold_out")) StatusPill("sold out")
    }
}

@Composable
private fun StatusPill(status: String) {
    Surface(color = if (status == "delivered") Color(0xFFE1F4E8) else Color(0xFFFFF1D8), shape = RoundedCornerShape(50)) {
        Text(status.replace('_', ' '), modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp), style = MaterialTheme.typography.labelSmall, color = DeepGreen)
    }
}

private fun jsonObjects(array: JSONArray): List<JSONObject> = (0 until array.length()).mapNotNull { array.optJSONObject(it) }
