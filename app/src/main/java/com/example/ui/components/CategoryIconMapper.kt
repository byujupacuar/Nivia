package com.example.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.AttachMoney
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CardGiftcard
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.CreditCard
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Flight
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.MedicalServices
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.Pets
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.ShoppingBag
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.Subscriptions
import androidx.compose.material.icons.rounded.Work
import androidx.compose.ui.graphics.vector.ImageVector

data class CategoryIconOption(
    val key: String,
    val label: String,
    val icon: ImageVector
)

object CategoryIconMapper {
    val options: List<CategoryIconOption> = listOf(
        CategoryIconOption("restaurant", "Comida", Icons.Rounded.Restaurant),
        CategoryIconOption("car", "Transporte", Icons.Rounded.DirectionsCar),
        CategoryIconOption("home", "Hogar", Icons.Rounded.Home),
        CategoryIconOption("bolt", "Servicios", Icons.Rounded.Bolt),
        CategoryIconOption("medical", "Salud", Icons.Rounded.MedicalServices),
        CategoryIconOption("shopping", "Compras", Icons.Rounded.ShoppingBag),
        CategoryIconOption("movie", "Ocio", Icons.Rounded.Movie),
        CategoryIconOption("subscriptions", "Suscripciones", Icons.Rounded.Subscriptions),
        CategoryIconOption("flight", "Viajes", Icons.Rounded.Flight),
        CategoryIconOption("school", "Educación", Icons.Rounded.School),
        CategoryIconOption("pets", "Mascotas", Icons.Rounded.Pets),
        CategoryIconOption("gaming", "Juegos", Icons.Rounded.SportsEsports),
        CategoryIconOption("work", "Trabajo", Icons.Rounded.Work),
        CategoryIconOption("savings", "Ahorro", Icons.Rounded.Savings),
        CategoryIconOption("gift", "Regalos", Icons.Rounded.CardGiftcard),
        CategoryIconOption("wallet", "Efectivo", Icons.Rounded.AccountBalanceWallet),
        CategoryIconOption("bank", "Banco", Icons.Rounded.AccountBalance),
        CategoryIconOption("card", "Tarjeta", Icons.Rounded.CreditCard),
        CategoryIconOption("cash", "Billetes", Icons.Rounded.Payments),
        CategoryIconOption("money", "Ingresos", Icons.Rounded.AttachMoney),
        CategoryIconOption("category", "Otros", Icons.Rounded.Category)
    )

    val accountOptions: List<CategoryIconOption> = listOf(
        CategoryIconOption("wallet", "Efectivo", Icons.Rounded.AccountBalanceWallet),
        CategoryIconOption("bank", "Banco", Icons.Rounded.AccountBalance),
        CategoryIconOption("card", "Tarjeta", Icons.Rounded.CreditCard),
        CategoryIconOption("savings", "Ahorros", Icons.Rounded.Savings),
        CategoryIconOption("cash", "Billetes", Icons.Rounded.Payments),
        CategoryIconOption("money", "Otro", Icons.Rounded.AttachMoney)
    )

    fun iconForKey(key: String): ImageVector {
        return options.firstOrNull { it.key == key }?.icon ?: Icons.Rounded.Category
    }
}
