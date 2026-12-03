# Sign-in for the web app. The Lite tier with the classic hosted UI keeps a single-user
# deployment inside Cognito's permanent free tier (10,000 monthly active users).
resource "aws_cognito_user_pool" "main" {
  name           = "hit-telemetry-users"
  user_pool_tier = "LITE"

  # Accounts are created by an administrator only; there is no public sign-up.
  admin_create_user_config {
    allow_admin_create_user_only = true
  }

  username_attributes      = ["email"]
  auto_verified_attributes = ["email"]

  password_policy {
    minimum_length                   = 12
    require_lowercase                = true
    require_uppercase                = true
    require_numbers                  = true
    require_symbols                  = false
    temporary_password_validity_days = 7
  }

  account_recovery_setting {
    recovery_mechanism {
      name     = "verified_email"
      priority = 1
    }
  }

  deletion_protection = var.environment == "prod" ? "ACTIVE" : "INACTIVE"
}

resource "aws_cognito_user_pool_domain" "main" {
  domain                = var.cognito_domain_prefix
  user_pool_id          = aws_cognito_user_pool.main.id
  managed_login_version = 1
}

# Public browser client: authorization code flow with PKCE, no client secret.
resource "aws_cognito_user_pool_client" "web" {
  name         = "hit-telemetry-web"
  user_pool_id = aws_cognito_user_pool.main.id

  generate_secret                      = false
  allowed_oauth_flows_user_pool_client = true
  allowed_oauth_flows                  = ["code"]
  allowed_oauth_scopes                 = ["openid", "profile", "email"]
  supported_identity_providers         = ["COGNITO"]
  explicit_auth_flows                  = ["ALLOW_REFRESH_TOKEN_AUTH"]
  prevent_user_existence_errors        = "ENABLED"
  enable_token_revocation              = true

  callback_urls = [for origin in var.frontend_allowed_origins : "${origin}/auth/callback"]
  logout_urls   = [for origin in var.frontend_allowed_origins : "${origin}/"]

  access_token_validity  = 15
  id_token_validity      = 15
  refresh_token_validity = 30
  token_validity_units {
    access_token  = "minutes"
    id_token      = "minutes"
    refresh_token = "days"
  }
}
