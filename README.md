# LoanApp - AI-Powered Loan & Credit Management System


A sophisticated, AI-powered loan and credit management system built with Spring Boot 3 and integrated with Google's Gemini AI for intelligent credit scoring and risk assessment.

## 🚀 Features

### Core Functionality
- **Multi-User Authentication & Authorization** (Customer, Loan Officer, Admin roles)
- **Loan Application Management** with document upload support
- **AI-Powered Credit Scoring** using Google Gemini AI
- **Automated Payment Processing** with Stripe integration
- **Real-time Notifications** via Email and In-app messaging
- **Comprehensive Reporting** with PDF generation
- **Dashboard Analytics** for administrators

### AI-Powered Credit Scoring
- **Google Gemini AI Integration** for intelligent credit analysis
- **Advanced Risk Assessment** with detailed recommendations
- **Fallback Rule-based Scoring** when AI is unavailable
- **Real-time Score Generation** with circuit breaker pattern
- **Multi-factor Analysis** including income, employment, and documentation

### Payment & Financial Management
- **Stripe Payment Integration** for secure transactions
- **Automated EMI Scheduling** and reminders
- **Overdue Payment Management** with late fee calculations
- **Payment History Tracking** and reconciliation
- **Financial Reporting** and analytics

## 🏗️ Architecture

### Technology Stack
- **Backend**: Spring Boot 3.5.5, Java 21
- **Database**: MySQL 8.0 with JPA/Hibernate
- **AI Integration**: Google Gemini AI API
- **Payment Processing**: Stripe API
- **File Storage**: AWS S3 / Cloudinary
- **Email**: Spring Mail with SMTP
- **Documentation**: OpenAPI/Swagger
- **Testing**: JUnit 5, Testcontainers, WireMock

### Key Design Patterns
- **Circuit Breaker**: Resilience4J for AI API calls
- **Retry Mechanism**: Automatic retry for failed operations
- **Async Processing**: Non-blocking AI score generation
- **Event-Driven**: Notification system with observers
- **Repository Pattern**: Clean data access layer

## 📁 Project Structure

```
src/main/java/com/fintech/loanapp/
├── config/              # Configuration classes
├── controller/          # REST API controllers
├── dto/                 # Data Transfer Objects
├── entity/             # JPA entities
├── exception/          # Custom exception handling
├── mapper/             # Entity-DTO mappers
├── repository/         # Data access layer
├── security/           # Security configuration
├── service/            # Business logic layer
└── integration/        # Integration tests

src/main/resources/
├── application.properties  # Application configuration
└── static/                 # Static resources
```

## 🚀 Quick Start

### Prerequisites
- Java 21 or higher
- Maven 3.6+
- MySQL 8.0
- Stripe Account (for payments)
- Google AI API Key (for Gemini AI)

### Installation

1. **Clone the repository**
```bash
git clone https://github.com/Shudhu7/loanapp.git
cd loanapp
```

2. **Set up MySQL Database**
```sql
CREATE DATABASE loanapp_db;
CREATE USER 'loanapp_user'@'localhost' IDENTIFIED BY 'your_password';
GRANT ALL PRIVILEGES ON loanapp_db.* TO 'loanapp_user'@'localhost';
FLUSH PRIVILEGES;
```

3. **Configure Environment Variables**
```bash
export GEMINI_API_KEY=your_gemini_api_key_here
export STRIPE_API_KEY=sk_test_your_stripe_key
export STRIPE_WEBHOOK_SECRET=whsec_your_webhook_secret
export MAIL_USERNAME=your_email@gmail.com
export MAIL_PASSWORD=your_app_password
export JWT_SECRET=your_jwt_secret_key_32_characters_min
```

4. **Update Application Properties**
```properties
# Database Configuration
spring.datasource.url=jdbc:mysql://localhost:3306/loanapp_db
spring.datasource.username=loanapp_user
spring.datasource.password=your_password

# Gemini AI Configuration
gemini.api.key=${GEMINI_API_KEY}

# Stripe Configuration
stripe.api.key=${STRIPE_API_KEY}
stripe.webhook.secret=${STRIPE_WEBHOOK_SECRET}

# Email Configuration
spring.mail.username=${MAIL_USERNAME}
spring.mail.password=${MAIL_PASSWORD}
```

5. **Build and Run**
```bash
mvn clean install
mvn spring-boot:run
```

The application will be available at `http://localhost:8080`

## 📚 API Documentation

### Swagger UI
Access the interactive API documentation at:
```
http://localhost:8080/swagger-ui.html
```

### Key API Endpoints

#### Authentication
```
POST /api/auth/register     # User registration
POST /api/auth/login        # User login
POST /api/auth/refresh      # Refresh JWT token
POST /api/auth/logout       # User logout
```

#### Loan Management
```
POST /api/loans/apply       # Submit loan application
GET  /api/loans/{id}        # Get loan details
PUT  /api/loans/{id}/approve # Approve/reject loan
GET  /api/loans/pending     # Get pending loans
```

#### AI Credit Scoring
```
POST /api/ai/score/{loanId}    # Generate AI credit score
GET  /api/ai/report/{loanId}   # Get AI report
GET  /api/ai/statistics        # Get AI statistics
```

#### Payment Management
```
POST /api/payments/create-intent  # Create payment intent
POST /api/payments/confirm/{id}   # Confirm payment
GET  /api/payments/{loanId}/history # Payment history
```

## 🤖 AI Integration

### Gemini AI Setup

1. **Get API Key from Google AI Studio**
   - Visit [Google AI Studio](https://makersuite.google.com/app/apikey)
   - Create a new API key
   - Set the `GEMINI_API_KEY` environment variable

2. **AI Features**
   - **Credit Score Generation**: 300-850 range with risk assessment
   - **Risk Level Classification**: LOW, MEDIUM, HIGH, VERY_HIGH
   - **Detailed Recommendations**: Loan officer guidance
   - **Factor Analysis**: Key contributing elements

3. **Fallback Logic**
   - Rule-based scoring when AI is unavailable
   - Income-to-loan ratio analysis
   - Employment stability assessment
   - Documentation completeness check

### AI Prompt Engineering
The system uses sophisticated prompts for accurate credit analysis:
- Financial ratio calculations
- Indian market context
- Regulatory compliance considerations
- Demographic factor analysis

## 💳 Payment Integration

### Stripe Setup

1. **Create Stripe Account**
   - Sign up at [Stripe Dashboard](https://dashboard.stripe.com)
   - Get your API keys from the dashboard

2. **Configure Webhooks**
   ```
   Endpoint URL: https://yourdomain.com/api/webhooks/stripe
   Events: payment_intent.succeeded, payment_intent.payment_failed
   ```

3. **Test Payment Flow**
   - Use test card: `4242 4242 4242 4242`
   - Any future expiry date
   - Any 3-digit CVC

## 📧 Email Configuration

### Gmail SMTP Setup

1. **Enable 2-Factor Authentication** on your Gmail account
2. **Generate App Password**:
   - Go to Google Account settings
   - Security → App passwords
   - Generate password for "Mail"
3. **Configure in application.properties**:
   ```properties
   spring.mail.username=your-email@gmail.com
   spring.mail.password=your-app-password
   ```

## 🧪 Testing

### Running Tests

```bash
# Unit tests
mvn test

# Integration tests
mvn test -Dspring.profiles.active=test

# AI Integration tests (requires API key)
export GEMINI_API_KEY=your_key
export RUN_PERFORMANCE_TESTS=true
mvn test -Dtest=*IntegrationTest

# Performance tests
mvn test -Dtest=*PerformanceTest
```

### Test Coverage
- **Unit Tests**: Service layer logic
- **Integration Tests**: Full application flow
- **AI Tests**: Gemini API integration
- **Performance Tests**: AI response times
- **Security Tests**: Authentication & authorization

## 🔧 Configuration

### Key Configuration Properties

```properties
# Application Settings
app.name=LoanApp
app.version=1.0.0
app.default.interest-rate=12.5

# JWT Configuration
app.jwt.expiration=86400000
app.jwt.refresh.expiration=2592000000

# File Upload
spring.servlet.multipart.max-file-size=10MB
spring.servlet.multipart.max-request-size=10MB

# Gemini AI
gemini.model=gemini-1.5-pro
gemini.api.url=https://generativelanguage.googleapis.com/v1beta/models/{model}:generateContent

# Circuit Breaker
resilience4j.circuitbreaker.instances.gemini-api.failure-rate-threshold=60
resilience4j.retry.instances.gemini-api.max-attempts=3
```

### Security Configuration
- **JWT-based authentication** with refresh tokens
- **Role-based authorization** (CUSTOMER, LOAN_OFFICER, ADMIN)
- **Password encryption** using BCrypt
- **Account lockout** after failed login attempts
- **CORS configuration** for frontend integration

## 🚀 Deployment

### Docker Deployment

1. **Create Dockerfile**
```dockerfile
FROM openjdk:21-jdk-slim
COPY target/loanapp-0.0.1-SNAPSHOT.jar app.jar
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app.jar"]
```

2. **Build and run**
```bash
mvn clean package
docker build -t loanapp .
docker run -p 8080:8080 --env-file .env loanapp
```

### Production Considerations
- Use production database (not H2)
- Configure proper logging levels
- Set up monitoring and health checks
- Use secure JWT secrets
- Enable HTTPS
- Configure proper CORS origins

## 📊 Monitoring & Logging

### Application Monitoring
- **Spring Boot Actuator** endpoints
- **Health checks** at `/actuator/health`
- **Metrics** at `/actuator/metrics`
- **Custom logging** with structured format

### AI Performance Monitoring
- Response time tracking
- Success/failure rates
- Fallback usage statistics
- Circuit breaker metrics

## 🤝 Contributing

1. Fork the repository
2. Create a feature branch (`git checkout -b feature/AmazingFeature`)
3. Commit your changes (`git commit -m 'Add some AmazingFeature'`)
4. Push to the branch (`git push origin feature/AmazingFeature`)
5. Open a Pull Request

### Development Guidelines
- Follow Spring Boot best practices
- Write comprehensive tests
- Update documentation
- Use meaningful commit messages
- Ensure AI integration tests pass

## 📝 License

This project is licensed under the MIT License - see the [LICENSE](LICENSE) file for details.

## 🙏 Acknowledgments

- **Google Gemini AI** for intelligent credit scoring
- **Stripe** for secure payment processing
- **Spring Boot Community** for excellent framework
- **Open Source Contributors** for various libraries used

## 📞 Support

For support and questions:
- **Documentation**: [API Docs](http://localhost:8080/swagger-ui.html)
- **Issues**: [GitHub Issues](https://github.com/Shudhu7/loanapp/issues)

### Version History
- **v1.0.0** - Initial release with AI integration
- **v0.9.0** - Beta release with core features
- **v0.8.0** - Alpha release with basic functionality

---
