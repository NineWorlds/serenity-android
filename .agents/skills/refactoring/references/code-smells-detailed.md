# Code Smells - Detailed Examples

This document provides extended examples for each code smell covered in the refactoring skill.

## 1. Long Method/Function

### Extended Example

```kotlin
// BAD: 200-line function handling entire order process
suspend fun processOrder(orderId: String) {
    // Fetch order (50 lines)
    val response = apiClient.getOrder(orderId)
    if (response.code != 200) throw Exception("Failed to fetch")
    val orderJson = response.body
    val order = Json.decodeFromString<Order>(orderJson)
    log("Fetched order: ${order.id}")
    
    // Validate order (30 lines)
    if (order.items.isEmpty()) throw ValidationException("No items")
    if (order.total <= 0) throw ValidationException("Invalid total")
    if (order.user == null) throw ValidationException("No user")
    if (!order.user.isActive) throw ValidationException("User inactive")
    
    // Calculate pricing (40 lines)
    var subtotal = 0.0
    order.items.forEach { item ->
        val price = priceRepository.getPrice(item.id)
        val discount = discountService.calculate(item, order.user)
        subtotal += (price - discount) * item.quantity
    }
    val tax = subtotal * TAX_RATE
    val shipping = calculateShipping(order, subtotal)
    val total = subtotal + tax + shipping
    
    // Update inventory (30 lines)
    order.items.forEach { item ->
        val current = inventoryRepository.get(item.id)
        if (current < item.quantity) throw OutOfStockException()
        inventoryRepository.update(item.id, current - item.quantity)
        auditLog.record("Inventory updated", item.id)
    }
    
    // Create shipment (20 lines)
    val shipment = Shipment(
        orderId = order.id,
        address = order.shippingAddress,
        items = order.items,
        carrier = selectBestCarrier(order)
    )
    shipmentRepository.save(shipment)
    
    // Send notifications (30 lines)
    emailService.send(
        to = order.user.email,
        subject = "Order Confirmed #${order.id}",
        body = generateOrderEmail(order)
    )
    smsService.send(
        to = order.user.phone,
        message = "Order #${order.id} confirmed"
    )
    pushService.send(
        userId = order.user.id,
        title = "Order Confirmed",
        body = "Your order has been confirmed"
    )
}

// GOOD: Broken into focused, testable functions
suspend fun processOrder(orderId: String): OrderResult {
    val order = fetchOrder(orderId)
    validateOrder(order)
    val pricing = calculatePricing(order)
    updateInventory(order)
    val shipment = createShipment(order)
    sendNotifications(order, pricing, shipment)
    return OrderResult(order, pricing, shipment)
}

private suspend fun fetchOrder(orderId: String): Order {
    val response = apiClient.getOrder(orderId)
    if (response.code != 200) {
        throw OrderFetchException("Failed to fetch order $orderId")
    }
    return Json.decodeFromString(response.body)
}

private fun validateOrder(order: Order) {
    require(order.items.isNotEmpty()) { "Order must have items" }
    require(order.total > 0) { "Order total must be positive" }
    require(order.user?.isActive == true) { "User must be active" }
}

private fun calculatePricing(order: Order): PricingResult {
    val subtotal = order.items.sumOf { item ->
        val price = priceRepository.getPrice(item.id)
        val discount = discountService.calculate(item, order.user)
        (price - discount) * item.quantity
    }
    val tax = subtotal * TAX_RATE
    val shipping = calculateShipping(order, subtotal)
    return PricingResult(subtotal, tax, shipping, subtotal + tax + shipping)
}

private suspend fun updateInventory(order: Order) {
    order.items.forEach { item ->
        inventoryRepository.decrementStock(item.id, item.quantity)
        auditLog.record("Inventory updated for item ${item.id}")
    }
}

private suspend fun createShipment(order: Order): Shipment {
    return Shipment(
        orderId = order.id,
        address = order.shippingAddress,
        items = order.items,
        carrier = selectBestCarrier(order)
    ).also { shipmentRepository.save(it) }
}

private suspend fun sendNotifications(
    order: Order,
    pricing: PricingResult,
    shipment: Shipment
) {
    notificationService.sendOrderConfirmation(order, pricing, shipment)
}
```

## 2. Duplicated Code

### Extended Example with Multiple Duplications

```kotlin
// BAD: Duplicated discount logic across multiple places
class UserService {
    fun calculateUserDiscount(user: User): Double {
        return when (user.membership) {
            "gold" -> user.total * 0.2
            "silver" -> user.total * 0.1
            "bronze" -> user.total * 0.05
            else -> 0.0
        }
    }
}

class OrderService {
    fun calculateOrderDiscount(order: Order): Double {
        return when (order.user.membership) {
            "gold" -> order.total * 0.2
            "silver" -> order.total * 0.1
            "bronze" -> order.total * 0.05
            else -> 0.0
        }
    }
}

class CheckoutService {
    fun applyCheckoutDiscount(user: User, total: Double): Double {
        val rate = when (user.membership) {
            "gold" -> 0.2
            "silver" -> 0.1
            "bronze" -> 0.05
            else -> 0.0
        }
        return total * rate
    }
}

// GOOD: Extract common logic and use sealed classes for type safety
sealed class Membership(val discountRate: Double) {
    object Gold : Membership(0.2)
    object Silver : Membership(0.1)
    object Bronze : Membership(0.05)
    object None : Membership(0.0)
    
    companion object {
        fun from(name: String): Membership = when (name.lowercase()) {
            "gold" -> Gold
            "silver" -> Silver
            "bronze" -> Bronze
            else -> None
        }
    }
}

object DiscountCalculator {
    fun calculate(membership: Membership, total: Double): Double {
        return total * membership.discountRate
    }
}

class UserService {
    fun calculateUserDiscount(user: User): Double {
        return DiscountCalculator.calculate(user.membership, user.total)
    }
}

class OrderService {
    fun calculateOrderDiscount(order: Order): Double {
        return DiscountCalculator.calculate(order.user.membership, order.total)
    }
}

class CheckoutService {
    fun applyCheckoutDiscount(user: User, total: Double): Double {
        return DiscountCalculator.calculate(user.membership, total)
    }
}
```

## 3. Large Class/Module

### Extended Example: God Class Breakdown

```kotlin
// BAD: 500+ line class doing everything
class UserManager(
    private val database: Database,
    private val apiClient: ApiClient,
    private val emailClient: EmailClient,
    private val smsClient: SmsClient,
    private val fileStorage: FileStorage,
    private val paymentGateway: PaymentGateway,
    private val analyticsTracker: AnalyticsTracker
) {
    // User CRUD (100 lines)
    fun createUser(data: UserData): User { /* ... */ }
    fun updateUser(id: String, data: UserData) { /* ... */ }
    fun deleteUser(id: String) { /* ... */ }
    fun getUser(id: String): User { /* ... */ }
    fun listUsers(filter: UserFilter): List<User> { /* ... */ }
    
    // Email operations (80 lines)
    fun sendWelcomeEmail(user: User) { /* ... */ }
    fun sendPasswordResetEmail(user: User) { /* ... */ }
    fun sendNewsletterEmail(user: User) { /* ... */ }
    fun sendPromotionalEmail(user: User) { /* ... */ }
    
    // SMS operations (60 lines)
    fun sendVerificationSms(user: User) { /* ... */ }
    fun sendAlertSms(user: User, message: String) { /* ... */ }
    
    // Report generation (100 lines)
    fun generateUserReport(timeframe: TimeFrame): Report { /* ... */ }
    fun generateActivityReport(userId: String): Report { /* ... */ }
    fun exportUserData(format: ExportFormat): File { /* ... */ }
    
    // Payment handling (80 lines)
    fun processPayment(user: User, amount: Double) { /* ... */ }
    fun refundPayment(user: User, transactionId: String) { /* ... */ }
    fun updatePaymentMethod(user: User, method: PaymentMethod) { /* ... */ }
    
    // Address validation (40 lines)
    fun validateAddress(address: Address): Boolean { /* ... */ }
    fun geocodeAddress(address: Address): Coordinates { /* ... */ }
    
    // Analytics (40 lines)
    fun trackUserEvent(user: User, event: String) { /* ... */ }
    fun trackConversion(user: User) { /* ... */ }
}

// GOOD: Single Responsibility - Each class does one thing well
class UserRepository(private val database: Database) {
    fun create(data: UserData): User = database.users.insert(data)
    fun update(id: String, data: UserData) = database.users.update(id, data)
    fun delete(id: String) = database.users.delete(id)
    fun findById(id: String): User? = database.users.findById(id)
    fun findAll(filter: UserFilter): List<User> = database.users.query(filter)
}

class EmailNotificationService(private val emailClient: EmailClient) {
    fun sendWelcomeEmail(user: User) {
        emailClient.send(
            to = user.email,
            template = "welcome",
            data = mapOf("name" to user.name)
        )
    }
    
    fun sendPasswordResetEmail(user: User, resetToken: String) {
        emailClient.send(
            to = user.email,
            template = "password-reset",
            data = mapOf("token" to resetToken)
        )
    }
    
    fun sendNewsletter(user: User, newsletter: Newsletter) {
        emailClient.send(
            to = user.email,
            template = "newsletter",
            data = newsletter.toTemplateData()
        )
    }
}

class SmsNotificationService(private val smsClient: SmsClient) {
    fun sendVerificationCode(user: User, code: String) {
        smsClient.send(user.phone, "Your verification code is: $code")
    }
    
    fun sendAlert(user: User, message: String) {
        smsClient.send(user.phone, message)
    }
}

class UserReportService(
    private val userRepository: UserRepository,
    private val activityRepository: ActivityRepository
) {
    fun generateUserReport(timeframe: TimeFrame): Report {
        val users = userRepository.findAll(UserFilter(timeframe = timeframe))
        return Report(
            totalUsers = users.size,
            activeUsers = users.count { it.isActive },
            newUsers = users.count { it.createdAt in timeframe }
        )
    }
    
    fun generateActivityReport(userId: String): ActivityReport {
        val activities = activityRepository.findByUserId(userId)
        return ActivityReport(userId, activities)
    }
}

class PaymentService(private val paymentGateway: PaymentGateway) {
    fun processPayment(user: User, amount: Double): PaymentResult {
        return paymentGateway.charge(
            customerId = user.paymentCustomerId,
            amount = amount
        )
    }
    
    fun refund(transactionId: String): RefundResult {
        return paymentGateway.refund(transactionId)
    }
    
    fun updatePaymentMethod(user: User, method: PaymentMethod) {
        paymentGateway.updateCustomer(user.paymentCustomerId, method)
    }
}

class AddressValidationService(private val geocodingApi: GeocodingApi) {
    fun validate(address: Address): ValidationResult {
        val standardized = geocodingApi.standardize(address)
        return ValidationResult(
            isValid = standardized != null,
            standardizedAddress = standardized
        )
    }
    
    fun geocode(address: Address): Coordinates? {
        return geocodingApi.geocode(address)
    }
}

class UserAnalyticsService(private val analyticsTracker: AnalyticsTracker) {
    fun trackUserEvent(user: User, eventName: String, properties: Map<String, Any> = emptyMap()) {
        analyticsTracker.track(
            userId = user.id,
            event = eventName,
            properties = properties + mapOf("user_id" to user.id)
        )
    }
    
    fun trackConversion(user: User, conversionType: String, value: Double) {
        analyticsTracker.trackConversion(
            userId = user.id,
            type = conversionType,
            value = value
        )
    }
}
```

## 4. Long Parameter List - Advanced Patterns

### Builder Pattern with Kotlin DSL

```kotlin
// Complex user creation with many optional parameters
class UserBuilder {
    var email: String = ""
    var password: String = ""
    var name: String = ""
    var age: Int? = null
    var phoneNumber: String? = null
    var address: Address? = null
    var preferences: UserPreferences? = null
    var avatar: String? = null
    var bio: String? = null
    var socialLinks: Map<String, String> = emptyMap()
    var metadata: Map<String, String> = emptyMap()
    
    fun address(block: AddressBuilder.() -> Unit) {
        address = AddressBuilder().apply(block).build()
    }
    
    fun preferences(block: PreferencesBuilder.() -> Unit) {
        preferences = PreferencesBuilder().apply(block).build()
    }
    
    fun build(): User {
        require(email.isNotBlank()) { "Email is required" }
        require(password.isNotBlank()) { "Password is required" }
        require(name.isNotBlank()) { "Name is required" }
        
        return User(
            email = email,
            password = hashPassword(password),
            name = name,
            age = age,
            phoneNumber = phoneNumber,
            address = address,
            preferences = preferences ?: UserPreferences.default(),
            avatar = avatar,
            bio = bio,
            socialLinks = socialLinks,
            metadata = metadata
        )
    }
}

fun buildUser(block: UserBuilder.() -> Unit): User {
    return UserBuilder().apply(block).build()
}

// Usage
val user = buildUser {
    email = "user@openai.com"
    password = "secure123"
    name = "John Doe"
    age = 30
    phoneNumber = "+1-555-1234"
    
    address {
        street = "123 Main St"
        city = "Springfield"
        state = "IL"
        zipCode = "62701"
        country = "US"
    }
    
    preferences {
        emailNotifications = true
        smsNotifications = false
        theme = Theme.DARK
        language = "en"
    }
    
    socialLinks = mapOf(
        "twitter" to "@johndoe",
        "linkedin" to "john-doe"
    )
}
```

## 5. Feature Envy - Tell, Don't Ask

### Extended Example

```kotlin
// BAD: Order class is overly interested in User's internal data
class Order(
    val id: String,
    val items: List<OrderItem>,
    val total: Double
) {
    fun calculateDiscount(user: User): Double {
        // Order is asking User for all its internal details
        val baseDiscount = when {
            user.membershipLevel == "gold" -> 0.2
            user.membershipLevel == "silver" -> 0.1
            user.membershipLevel == "bronze" -> 0.05
            else -> 0.0
        }
        
        val loyaltyBonus = when {
            user.accountAge > 730 -> 0.05  // 2 years
            user.accountAge > 365 -> 0.03  // 1 year
            else -> 0.0
        }
        
        val volumeBonus = when {
            user.totalPurchases > 10000 -> 0.10
            user.totalPurchases > 5000 -> 0.05
            else -> 0.0
        }
        
        return total * (baseDiscount + loyaltyBonus + volumeBonus)
    }
    
    fun canProcessOrder(user: User): Boolean {
        // Order checking User's internal state
        return user.isActive &&
                user.emailVerified &&
                user.paymentMethodValid &&
                user.creditLimit >= total &&
                !user.isSuspended
    }
}

// GOOD: User knows its own business logic
class User(
    val id: String,
    val membershipLevel: Membership,
    val accountAge: Int,
    val totalPurchases: Double,
    val isActive: Boolean,
    val emailVerified: Boolean,
    val paymentMethodValid: Boolean,
    val creditLimit: Double,
    val isSuspended: Boolean
) {
    fun getDiscountRate(): Double {
        val baseRate = membershipLevel.discountRate
        val loyaltyBonus = calculateLoyaltyBonus()
        val volumeBonus = calculateVolumeBonus()
        return baseRate + loyaltyBonus + volumeBonus
    }
    
    private fun calculateLoyaltyBonus(): Double = when {
        accountAge > 730 -> 0.05
        accountAge > 365 -> 0.03
        else -> 0.0
    }
    
    private fun calculateVolumeBonus(): Double = when {
        totalPurchases > 10000 -> 0.10
        totalPurchases > 5000 -> 0.05
        else -> 0.0
    }
    
    fun canPlaceOrder(orderTotal: Double): OrderEligibility {
        val reasons = mutableListOf<String>()
        
        if (!isActive) reasons.add("Account not active")
        if (!emailVerified) reasons.add("Email not verified")
        if (!paymentMethodValid) reasons.add("Invalid payment method")
        if (creditLimit < orderTotal) reasons.add("Insufficient credit limit")
        if (isSuspended) reasons.add("Account suspended")
        
        return if (reasons.isEmpty()) {
            OrderEligibility.Eligible
        } else {
            OrderEligibility.NotEligible(reasons)
        }
    }
}

sealed class OrderEligibility {
    object Eligible : OrderEligibility()
    data class NotEligible(val reasons: List<String>) : OrderEligibility()
}

class Order(
    val id: String,
    val items: List<OrderItem>,
    val total: Double
) {
    fun calculateDiscount(user: User): Double {
        return total * user.getDiscountRate()
    }
    
    fun process(user: User): Result<ProcessedOrder, OrderError> {
        return when (val eligibility = user.canPlaceOrder(total)) {
            is OrderEligibility.Eligible -> {
                Result.success(ProcessedOrder(this, user))
            }
            is OrderEligibility.NotEligible -> {
                Result.failure(OrderError.NotEligible(eligibility.reasons))
            }
        }
    }
}
```

## See Also

- [Design Patterns](./design-patterns.md) - Advanced pattern implementations
- [../SKILL.md](../SKILL.md) - Main refactoring guide

