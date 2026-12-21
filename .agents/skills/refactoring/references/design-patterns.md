# Design Patterns for Refactoring

Detailed implementations of design patterns commonly used during refactoring.

## Strategy Pattern

### Complete Implementation with Multiple Strategies

```kotlin
// Context: Shipping calculation system
interface ShippingStrategy {
    fun calculate(order: Order): ShippingCost
    fun estimateDelivery(order: Order): DeliveryEstimate
}

data class ShippingCost(
    val amount: Double,
    val currency: String = "USD"
)

data class DeliveryEstimate(
    val minDays: Int,
    val maxDays: Int,
    val guaranteed: Boolean = false
)

// Concrete Strategies
class StandardShipping : ShippingStrategy {
    override fun calculate(order: Order): ShippingCost {
        val baseCost = 5.99
        val freeShippingThreshold = 50.0
        
        return if (order.total >= freeShippingThreshold) {
            ShippingCost(0.0)
        } else {
            ShippingCost(baseCost)
        }
    }
    
    override fun estimateDelivery(order: Order): DeliveryEstimate {
        return DeliveryEstimate(minDays = 5, maxDays = 7)
    }
}

class ExpressShipping : ShippingStrategy {
    override fun calculate(order: Order): ShippingCost {
        val baseCost = 14.99
        val discountThreshold = 100.0
        val discountedCost = 9.99
        
        return if (order.total >= discountThreshold) {
            ShippingCost(discountedCost)
        } else {
            ShippingCost(baseCost)
        }
    }
    
    override fun estimateDelivery(order: Order): DeliveryEstimate {
        return DeliveryEstimate(minDays = 2, maxDays = 3)
    }
}

class OvernightShipping : ShippingStrategy {
    override fun calculate(order: Order): ShippingCost {
        return ShippingCost(29.99)
    }
    
    override fun estimateDelivery(order: Order): DeliveryEstimate {
        return DeliveryEstimate(minDays = 1, maxDays = 1, guaranteed = true)
    }
}

class InternationalShipping(
    private val destinationCountry: String,
    private val ratesTable: Map<String, Double>
) : ShippingStrategy {
    override fun calculate(order: Order): ShippingCost {
        val baseRate = ratesTable[destinationCountry] ?: 50.0
        val weightFactor = order.totalWeight * 2.0
        return ShippingCost(baseRate + weightFactor)
    }
    
    override fun estimateDelivery(order: Order): DeliveryEstimate {
        return DeliveryEstimate(minDays = 10, maxDays = 21)
    }
}

// Context that uses strategy
class ShippingService {
    fun calculateShipping(order: Order, strategy: ShippingStrategy): ShippingResult {
        val cost = strategy.calculate(order)
        val delivery = strategy.estimateDelivery(order)
        
        return ShippingResult(
            cost = cost,
            deliveryEstimate = delivery,
            strategyUsed = strategy::class.simpleName ?: "Unknown"
        )
    }
}

data class ShippingResult(
    val cost: ShippingCost,
    val deliveryEstimate: DeliveryEstimate,
    val strategyUsed: String
)

// Usage with factory pattern
object ShippingStrategyFactory {
    fun create(type: ShippingType, order: Order): ShippingStrategy {
        return when (type) {
            ShippingType.STANDARD -> StandardShipping()
            ShippingType.EXPRESS -> ExpressShipping()
            ShippingType.OVERNIGHT -> OvernightShipping()
            ShippingType.INTERNATIONAL -> InternationalShipping(
                destinationCountry = order.shippingAddress.country,
                ratesTable = loadInternationalRates()
            )
        }
    }
    
    private fun loadInternationalRates(): Map<String, Double> {
        return mapOf(
            "CA" to 15.0,
            "MX" to 20.0,
            "UK" to 35.0,
            "JP" to 45.0
        )
    }
}

enum class ShippingType {
    STANDARD, EXPRESS, OVERNIGHT, INTERNATIONAL
}

// Usage example
fun main() {
    val order = Order(
        total = 75.00,
        totalWeight = 5.0,
        shippingAddress = Address(country = "US")
    )
    
    val service = ShippingService()
    
    val standardResult = service.calculateShipping(
        order,
        ShippingStrategyFactory.create(ShippingType.STANDARD, order)
    )
    
    println("Standard: ${standardResult.cost.amount}, ${standardResult.deliveryEstimate.minDays}-${standardResult.deliveryEstimate.maxDays} days")
}
```

## Chain of Responsibility Pattern

### Complete Validation Chain Implementation

```kotlin
// Base validator class
abstract class Validator<T> {
    private var next: Validator<T>? = null
    
    fun setNext(validator: Validator<T>): Validator<T> {
        next = validator
        return validator
    }
    
    fun validate(data: T): ValidationResult {
        val error = doValidate(data)
        if (error != null) {
            return ValidationResult.Invalid(listOf(error))
        }
        
        return next?.validate(data) ?: ValidationResult.Valid
    }
    
    protected abstract fun doValidate(data: T): ValidationError?
}

// Validation result sealed class
sealed class ValidationResult {
    object Valid : ValidationResult()
    data class Invalid(val errors: List<ValidationError>) : ValidationResult()
    
    fun isValid() = this is Valid
    fun errors() = (this as? Invalid)?.errors ?: emptyList()
}

data class ValidationError(
    val field: String,
    val message: String,
    val code: String
)

// Concrete validators
class EmailRequiredValidator : Validator<UserRegistration>() {
    override fun doValidate(data: UserRegistration): ValidationError? {
        return if (data.email.isBlank()) {
            ValidationError(
                field = "email",
                message = "Email is required",
                code = "EMAIL_REQUIRED"
            )
        } else null
    }
}

class EmailFormatValidator : Validator<UserRegistration>() {
    private val emailRegex = Regex("^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+\$")
    
    override fun doValidate(data: UserRegistration): ValidationError? {
        return if (data.email.isNotEmpty() && !emailRegex.matches(data.email)) {
            ValidationError(
                field = "email",
                message = "Invalid email format",
                code = "EMAIL_INVALID"
            )
        } else null
    }
}

class EmailUniqueValidator(
    private val userRepository: UserRepository
) : Validator<UserRegistration>() {
    override fun doValidate(data: UserRegistration): ValidationError? {
        return if (userRepository.existsByEmail(data.email)) {
            ValidationError(
                field = "email",
                message = "Email already in use",
                code = "EMAIL_TAKEN"
            )
        } else null
    }
}

class PasswordRequiredValidator : Validator<UserRegistration>() {
    override fun doValidate(data: UserRegistration): ValidationError? {
        return if (data.password.isBlank()) {
            ValidationError(
                field = "password",
                message = "Password is required",
                code = "PASSWORD_REQUIRED"
            )
        } else null
    }
}

class PasswordStrengthValidator : Validator<UserRegistration>() {
    override fun doValidate(data: UserRegistration): ValidationError? {
        val password = data.password
        
        return when {
            password.length < 8 -> ValidationError(
                field = "password",
                message = "Password must be at least 8 characters",
                code = "PASSWORD_TOO_SHORT"
            )
            !password.any { it.isUpperCase() } -> ValidationError(
                field = "password",
                message = "Password must contain uppercase letter",
                code = "PASSWORD_NO_UPPERCASE"
            )
            !password.any { it.isDigit() } -> ValidationError(
                field = "password",
                message = "Password must contain a number",
                code = "PASSWORD_NO_NUMBER"
            )
            else -> null
        }
    }
}

class NameRequiredValidator : Validator<UserRegistration>() {
    override fun doValidate(data: UserRegistration): ValidationError? {
        return if (data.name.isBlank()) {
            ValidationError(
                field = "name",
                message = "Name is required",
                code = "NAME_REQUIRED"
            )
        } else null
    }
}

class AgeValidator : Validator<UserRegistration>() {
    override fun doValidate(data: UserRegistration): ValidationError? {
        return if (data.age < 18) {
            ValidationError(
                field = "age",
                message = "Must be 18 or older",
                code = "AGE_TOO_YOUNG"
            )
        } else null
    }
}

class CountryValidator(
    private val blockedCountries: Set<String>
) : Validator<UserRegistration>() {
    override fun doValidate(data: UserRegistration): ValidationError? {
        return if (data.country in blockedCountries) {
            ValidationError(
                field = "country",
                message = "Service not available in this country",
                code = "COUNTRY_BLOCKED"
            )
        } else null
    }
}

// Data class for validation
data class UserRegistration(
    val email: String,
    val password: String,
    val name: String,
    val age: Int,
    val country: String
)

// Builder for creating validation chain
class UserRegistrationValidatorBuilder(
    private val userRepository: UserRepository
) {
    fun build(): Validator<UserRegistration> {
        val blockedCountries = setOf("XX", "YY") // Example blocked countries
        
        return EmailRequiredValidator().apply {
            setNext(EmailFormatValidator())
                .setNext(EmailUniqueValidator(userRepository))
                .setNext(PasswordRequiredValidator())
                .setNext(PasswordStrengthValidator())
                .setNext(NameRequiredValidator())
                .setNext(AgeValidator())
                .setNext(CountryValidator(blockedCountries))
        }
    }
}

// Usage
class UserRegistrationService(
    private val userRepository: UserRepository
) {
    private val validator = UserRegistrationValidatorBuilder(userRepository).build()
    
    fun register(registration: UserRegistration): Result<User, ValidationResult> {
        return when (val validationResult = validator.validate(registration)) {
            is ValidationResult.Valid -> {
                val user = createUser(registration)
                Result.success(user)
            }
            is ValidationResult.Invalid -> {
                Result.failure(validationResult)
            }
        }
    }
    
    private fun createUser(registration: UserRegistration): User {
        // Create user logic
        return User(
            email = registration.email,
            name = registration.name,
            age = registration.age
        )
    }
}
```

## Observer Pattern for Refactoring Event Systems

```kotlin
// Subject interface
interface Subject<T> {
    fun attach(observer: Observer<T>)
    fun detach(observer: Observer<T>)
    fun notify(data: T)
}

// Observer interface
interface Observer<T> {
    fun update(data: T)
}

// Concrete subject
class OrderEventPublisher : Subject<OrderEvent> {
    private val observers = mutableListOf<Observer<OrderEvent>>()
    
    override fun attach(observer: Observer<OrderEvent>) {
        observers.add(observer)
    }
    
    override fun detach(observer: Observer<OrderEvent>) {
        observers.remove(observer)
    }
    
    override fun notify(data: OrderEvent) {
        observers.forEach { it.update(data) }
    }
    
    fun publishOrderPlaced(order: Order) {
        notify(OrderEvent.OrderPlaced(order))
    }
    
    fun publishOrderShipped(order: Order, tracking: String) {
        notify(OrderEvent.OrderShipped(order, tracking))
    }
    
    fun publishOrderDelivered(order: Order) {
        notify(OrderEvent.OrderDelivered(order))
    }
}

// Event types
sealed class OrderEvent {
    data class OrderPlaced(val order: Order) : OrderEvent()
    data class OrderShipped(val order: Order, val trackingNumber: String) : OrderEvent()
    data class OrderDelivered(val order: Order) : OrderEvent()
    data class OrderCancelled(val order: Order, val reason: String) : OrderEvent()
}

// Concrete observers
class EmailNotificationObserver(
    private val emailService: EmailService
) : Observer<OrderEvent> {
    override fun update(data: OrderEvent) {
        when (data) {
            is OrderEvent.OrderPlaced -> {
                emailService.sendOrderConfirmation(data.order)
            }
            is OrderEvent.OrderShipped -> {
                emailService.sendShippingNotification(data.order, data.trackingNumber)
            }
            is OrderEvent.OrderDelivered -> {
                emailService.sendDeliveryConfirmation(data.order)
            }
            is OrderEvent.OrderCancelled -> {
                emailService.sendCancellationNotification(data.order, data.reason)
            }
        }
    }
}

class AnalyticsObserver(
    private val analyticsService: AnalyticsService
) : Observer<OrderEvent> {
    override fun update(data: OrderEvent) {
        when (data) {
            is OrderEvent.OrderPlaced -> {
                analyticsService.trackEvent("order_placed", mapOf(
                    "order_id" to data.order.id,
                    "amount" to data.order.total
                ))
            }
            is OrderEvent.OrderShipped -> {
                analyticsService.trackEvent("order_shipped", mapOf(
                    "order_id" to data.order.id
                ))
            }
            is OrderEvent.OrderDelivered -> {
                analyticsService.trackEvent("order_delivered", mapOf(
                    "order_id" to data.order.id
                ))
            }
            is OrderEvent.OrderCancelled -> {
                analyticsService.trackEvent("order_cancelled", mapOf(
                    "order_id" to data.order.id,
                    "reason" to data.reason
                ))
            }
        }
    }
}

class InventoryObserver(
    private val inventoryService: InventoryService
) : Observer<OrderEvent> {
    override fun update(data: OrderEvent) {
        when (data) {
            is OrderEvent.OrderPlaced -> {
                // Reserve inventory
                data.order.items.forEach { item ->
                    inventoryService.reserve(item.productId, item.quantity)
                }
            }
            is OrderEvent.OrderShipped -> {
                // Commit reservation
                data.order.items.forEach { item ->
                    inventoryService.commitReservation(item.productId, item.quantity)
                }
            }
            is OrderEvent.OrderCancelled -> {
                // Release reservation
                data.order.items.forEach { item ->
                    inventoryService.releaseReservation(item.productId, item.quantity)
                }
            }
            else -> { /* No action needed */ }
        }
    }
}
```

## Template Method Pattern

```kotlin
// Abstract class defining the template
abstract class DataProcessor<T, R> {
    
    // Template method - defines the algorithm structure
    fun process(data: T): ProcessingResult<R> {
        return try {
            validate(data)
            val prepared = prepare(data)
            val transformed = transform(prepared)
            val result = save(transformed)
            notifySuccess(result)
            ProcessingResult.Success(result)
        } catch (e: Exception) {
            notifyFailure(e)
            ProcessingResult.Failure(e)
        }
    }
    
    // Steps that subclasses must implement
    protected abstract fun validate(data: T)
    protected abstract fun prepare(data: T): T
    protected abstract fun transform(data: T): R
    protected abstract fun save(result: R): R
    
    // Optional hooks with default implementation
    protected open fun notifySuccess(result: R) {
        println("Processing completed successfully")
    }
    
    protected open fun notifyFailure(error: Exception) {
        println("Processing failed: ${error.message}")
    }
}

sealed class ProcessingResult<T> {
    data class Success<T>(val data: T) : ProcessingResult<T>()
    data class Failure<T>(val error: Exception) : ProcessingResult<T>()
}

// Concrete implementation for CSV import
class CsvUserImportProcessor(
    private val userRepository: UserRepository,
    private val notificationService: NotificationService
) : DataProcessor<File, List<User>>() {
    
    override fun validate(data: File) {
        require(data.exists()) { "File does not exist" }
        require(data.extension == "csv") { "File must be CSV" }
        require(data.length() < 10_000_000) { "File too large" }
    }
    
    override fun prepare(data: File): File {
        // Could do preprocessing like removing BOM, normalizing line endings
        return data
    }
    
    override fun transform(data: File): List<User> {
        return data.readLines()
            .drop(1) // Skip header
            .map { line ->
                val parts = line.split(",")
                User(
                    email = parts[0].trim(),
                    name = parts[1].trim(),
                    age = parts[2].trim().toInt()
                )
            }
    }
    
    override fun save(result: List<User>): List<User> {
        return result.map { user ->
            userRepository.save(user)
        }
    }
    
    override fun notifySuccess(result: List<User>) {
        notificationService.send("CSV import completed: ${result.size} users imported")
    }
    
    override fun notifyFailure(error: Exception) {
        notificationService.sendError("CSV import failed: ${error.message}")
    }
}
```

## See Also

- [Code Smells Detailed](./code-smells-detailed.md) - Extended code smell examples
- [../SKILL.md](../SKILL.md) - Main refactoring guide

