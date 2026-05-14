package com.example.nammasantheledger

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll

import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Send
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.nammasantheledger.ui.theme.NammaSantheLedgerTheme
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import androidx.lifecycle.lifecycleScope


class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val db = AppDatabase.getDatabase(applicationContext)
        val viewModel = LedgerViewModel(db.transactionDao())
        val sessionManager = SessionManager(applicationContext)

        enableEdgeToEdge()

        setContent {
            NammaSantheLedgerTheme {

                val navController = rememberNavController()
                val scope = rememberCoroutineScope()

                val isLoggedIn by sessionManager.isLoggedIn.collectAsState(initial = false)
                val isUserLoggedIn by viewModel.isUserLoggedIn.collectAsState()

                val bottomNavRoutes = listOf("main", "history", "profile")
                val currentRoute = navController.currentBackStackEntryAsState().value?.destination?.route

                NavHost(
                    navController = navController,
                    startDestination = "splash"
                ) {

                    composable("splash") {
                        SplashScreenUI()
                        LaunchedEffect(isUserLoggedIn) {
                            if (isUserLoggedIn == true) {
                                navController.navigate("main") { popUpTo("splash") { inclusive = true } }
                            } else if (isUserLoggedIn == false) {
                                navController.navigate("login") { popUpTo("splash") { inclusive = true } }
                            }
                        }
                    }

                    composable("login") {
                        LoginScreen(
                            viewModel = viewModel,
                            onLoginSuccess = { email, userName ->
                                lifecycleScope.launch { sessionManager.setLoggedIn(email, userName) }
                                navController.navigate("main") { popUpTo("login") { inclusive = true } }
                            },
                            onNavigateToSignup = { navController.navigate("signup") }
                        )
                    }

                    composable("signup") {
                        SignupScreen(
                            viewModel = viewModel,
                            onSignupSuccess = { name, email ->
                                lifecycleScope.launch { sessionManager.setLoggedIn(email, name) }
                                navController.navigate("main") { popUpTo("login") { inclusive = true } }
                            }
                        )
                    }

                    composable("main") {
                        AppScaffold(currentRoute = "main", onTabSelected = { route ->
                            navController.navigate(route) { launchSingleTop = true; popUpTo("main") }
                        }) {
                            MainScreen(viewModel, navController, onNavigateToHistory = {})
                        }
                    }

                    composable("history") {
                        AppScaffold(currentRoute = "history", onTabSelected = { route ->
                            navController.navigate(route) { launchSingleTop = true; popUpTo("main") }
                        }) {
                            HistoryScreen(viewModel, onBack = { navController.popBackStack() })
                        }
                    }

                    composable("profile") {
                        val userName by sessionManager.loggedInName.collectAsState(initial = "")
                        val userEmail by sessionManager.loggedInEmail.collectAsState(initial = "")
                        AppScaffold(currentRoute = "profile", onTabSelected = { route ->
                            navController.navigate(route) { launchSingleTop = true; popUpTo("main") }
                        }) {
                            ProfileScreen(
                                onBack = { navController.popBackStack() },
                                onLogout = {
                                    navController.navigate("login") { popUpTo("main") { inclusive = true } }
                                },
                                userName = userName,
                                userEmail = userEmail
                            )
                        }
                    }
                }
            }
        }
    }
}

data class BottomNavItem(val route: String, val label: String, val icon: ImageVector)

@Composable
fun AppScaffold(
    currentRoute: String,
    onTabSelected: (String) -> Unit,
    content: @Composable () -> Unit
) {
    val items = listOf(
        BottomNavItem("main", "Home", Icons.Default.Home),
        BottomNavItem("history", "History", Icons.AutoMirrored.Filled.List),
        BottomNavItem("profile", "Profile", Icons.Default.Person)
    )

    Scaffold(
        bottomBar = {
            // Force a specific height to reduce the overall footprint
            Surface(
                tonalElevation = 3.dp,
                color = Color.White
            ) {
                NavigationBar(
                    containerColor = Color.White,
                    // REMOVED navigationBarsPadding() to kill the bottom gap
                    // Set a fixed height if the default is still too tall (e.g., 65.dp)
                    modifier = Modifier.height(105.dp)
                ) {
                    items.forEach { item ->
                        NavigationBarItem(
                            selected = currentRoute == item.route,
                            onClick = { onTabSelected(item.route) },
                            icon = { Icon(item.icon, contentDescription = item.label, modifier = Modifier.size(20.dp)) },
                            label = { Text(item.label, fontSize = 9.sp) }, // Smaller text
                            alwaysShowLabel = true
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        // Use the innerPadding but you can reduce it manually if needed
        Box(modifier = Modifier.padding(innerPadding)) {
            content()
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(
    viewModel: LedgerViewModel,
    navController: androidx.navigation.NavController,
    onNavigateToHistory: () -> Unit
) {
    var inputAmount by remember { mutableStateOf("") }
    // Add this near your other 'remember' variables
    // Start with keypad visible so it displays immediately.
    var isKeypadVisible by remember { mutableStateOf(true) }
    var customerName by remember { mutableStateOf("") }
    val focusManager = androidx.compose.ui.platform.LocalFocusManager.current
    val totalUdari by viewModel.totalUdariBalance.collectAsState()
    val totalPaid by viewModel.totalPaidBalance.collectAsState()
    val customerSummaries by viewModel.customerSummaries.collectAsState(initial = emptyList())
    val activeCustomer = customerSummaries.find { it.name.equals(customerName.trim(), ignoreCase = true) }
    val context = LocalContext.current

    Scaffold(
        containerColor = Color(0xFFF8F9FA),
        topBar = {
            // FIXED: Added statusBarsPadding so title isn't cut off by the notch/clock
            CenterAlignedTopAppBar(
                title = { Text("Namma Santhe Ledger", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Black) },
                modifier = Modifier
                    .statusBarsPadding()
                    .height(50.dp)
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .padding(innerPadding)
                .fillMaxSize()
                .padding(horizontal = 16.dp), // Increased slightly for better look
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // 1. COMPACT DASHBOARD
            CompactDashboard(totalUdari, totalPaid)

            Spacer(modifier = Modifier.height(16.dp)) // Reduced spacer

            // 2. INPUT CARD
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { isKeypadVisible = true },
                shape = RoundedCornerShape(12.dp)
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    OutlinedTextField(
                        value = customerName,
                        onValueChange = { customerName = it },
                        label = { Text("Name", fontSize = 12.sp) },
                        modifier = Modifier.fillMaxWidth().height(70.dp), // Reduced height
                        singleLine = true,
                        textStyle = androidx.compose.ui.text.TextStyle(fontSize = 14.sp)
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Amount:", fontSize = 15.sp, color = Color.Gray)
                        Text("₹$inputAmount", fontWeight = FontWeight.Bold, fontSize = 20.sp)
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // 3. REDUCED BUTTONS
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = {
                        val amount = inputAmount.toDoubleOrNull() ?: return@Button
                        if (customerName.isBlank()) return@Button
                        viewModel.addEntry(customerName.trim(), amount, true)
                        inputAmount = ""
                        // keep customerName as-is so user can quickly enter multiple amounts
                        isKeypadVisible = false
                    },
                    modifier = Modifier.weight(1f).height(42.dp), // Balanced height
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFE53935)),
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(0.dp)
                ) { Text("UDARI", fontSize = 12.sp, fontWeight = FontWeight.Bold) }

                Button(
                    onClick = {
                        val amount = inputAmount.toDoubleOrNull() ?: return@Button
                        if (customerName.isBlank()) return@Button
                        viewModel.addEntry(customerName.trim(), amount, false)
                        inputAmount = ""
                        customerName = ""
                        isKeypadVisible = false
                    },
                    modifier = Modifier.weight(1f).height(42.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF43A047)),
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(0.dp)
                ) { Text("RECEIVED", fontSize = 12.sp, fontWeight = FontWeight.Bold) }
            }

            // 4. THE FLEXIBLE BOTTOM AREA
            Box(modifier = Modifier.weight(1f)) {
                Column {
                    if (isKeypadVisible) {
                        PremiumKeypad(
                            onNumberClick = { if (inputAmount.length < 8) inputAmount += it },
                            onDelete = { if (inputAmount.isNotEmpty()) inputAmount = inputAmount.dropLast(1) }
                        )
                    } else {
                        if (customerName.isNotBlank() && activeCustomer != null) {
                            CustomerBalanceSection(listOf(activeCustomer), context)
                        }
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
fun CompactDashboard(totalUdari: Double, totalPaid: Double) {
    val netBalance = totalUdari - totalPaid
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(130.dp) // Cut another 5dp to be safe
            .clip(RoundedCornerShape(16.dp))
            .background(Brush.linearGradient(listOf(Color(0xFF1A237E), Color(0xFF3949AB))))
            .padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        Column {
            Text("NET OUTSTANDING", color = Color.White.copy(alpha = 0.7f), fontSize = 10.sp)
            Text(
                "₹${if (netBalance < 0) -netBalance else netBalance}",
                color = Color.White,
                fontSize = 22.sp,
                fontWeight = FontWeight.Black
            )
            Spacer(modifier = Modifier.weight(1f))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Column {
                    Text("Pending", color = Color.White.copy(alpha = 0.6f), fontSize = 9.sp)
                    Text("₹$totalUdari", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text("Received", color = Color.White.copy(alpha = 0.6f), fontSize = 9.sp)
                    Text("₹$totalPaid", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
fun DashboardStat(label: String, value: String, color: Color) {
    Column {
        Text(label, color = color.copy(alpha = 0.6f), style = MaterialTheme.typography.labelSmall)
        Text(value, color = color, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
fun PremiumKeypad(
    onNumberClick: (String) -> Unit,
    onDelete: () -> Unit
) {

    val haptic = LocalHapticFeedback.current

    val buttons = listOf(
        "1","2","3",
        "4","5","6",
        "7","8","9",
        ".","0","DEL"
    )

    LazyVerticalGrid(
        columns = GridCells.Fixed(3),
        modifier = Modifier.padding(horizontal = 5.dp)
    ) {

        items(buttons) { button ->

            ElevatedButton(

                onClick = {

                    haptic.performHapticFeedback(
                        HapticFeedbackType.TextHandleMove
                    )

                    if (button == "DEL") {
                        onDelete()
                    } else {
                        onNumberClick(button)
                    }
                },

                modifier = Modifier
                    .padding(4.dp)
                    .height(46.dp),

                shape = RoundedCornerShape(20.dp),

                colors = ButtonDefaults.elevatedButtonColors(
                    containerColor = Color.White
                )

            ) {

                Text(
                    text = button,
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.Black
                )
            }
        }
    }
}
@Composable
fun CustomerBalanceSection(
    customers: List<Customer>,
    context: android.content.Context
) {

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
    ) {

        Text(
            text = "Customer Balances",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold
        )

        Spacer(modifier = Modifier.height(10.dp))

        customers.take(5).forEach { customer ->

            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 12.dp),

                shape = RoundedCornerShape(22.dp),

                elevation = CardDefaults.cardElevation(
                    defaultElevation = 6.dp
                ),

                colors = CardDefaults.cardColors(
                    containerColor = Color.White
                )
            ) {

                Column(
                    modifier = Modifier.padding(18.dp)
                ) {

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {

                        Column {

                            Text(
                                text = customer.name,
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Bold
                            )

                            Spacer(modifier = Modifier.height(4.dp))

                            Text(
                                text = "Pending Balance",
                                color = Color.Gray
                            )
                        }

                        Text(
                            text = "₹${customer.pendingUdari}",
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 24.sp,
                            color = Color(0xFFD32F2F)
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {

                        Column {

                            Text(
                                text = "Udari Given",
                                color = Color.Gray
                            )

                            Text(
                                text = "₹${customer.pendingUdari + customer.totalPaid}",
                                fontWeight = FontWeight.Bold
                            )
                        }

                        Column(
                            horizontalAlignment = Alignment.End
                        ) {

                            Text(
                                text = "Amount Paid",
                                color = Color.Gray
                            )

                            Text(
                                text = "₹${customer.totalPaid}",
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF2E7D32)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    Button(
                        onClick = {

                            sendWhatsAppReminder(
                                context,
                                customer.name,
                                customer.pendingUdari
                            )
                        },

                        modifier = Modifier.fillMaxWidth(),

                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFF25D366)
                        ),

                        shape = RoundedCornerShape(16.dp)
                    ) {

                        Text(
                            text = "SEND REMINDER",
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}
fun sendWhatsAppReminder(
    context: android.content.Context,
    name: String,
    amount: Double
) {

    val message =
        "Namaste $name, your pending due is ₹$amount. Please settle it when possible."

    val intent = Intent(Intent.ACTION_VIEW).apply {

        data = Uri.parse(
            "https://api.whatsapp.com/send?text=${Uri.encode(message)}"
        )
    }

    context.startActivity(intent)
}
