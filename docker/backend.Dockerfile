# syntax=docker/dockerfile:1

FROM mcr.microsoft.com/dotnet/sdk:10.0 AS build
WORKDIR /src

# Copy csproj files first for better Docker layer caching
COPY backend/PocketBuddy.Domain/PocketBuddy.Domain.csproj backend/PocketBuddy.Domain/
COPY backend/PocketBuddy.Repository/PocketBuddy.Repository.csproj backend/PocketBuddy.Repository/
COPY backend/PocketBuddy.Services/PocketBuddy.Services.csproj backend/PocketBuddy.Services/
COPY backend/PocketBuddy.Api/PocketBuddy.Api.csproj backend/PocketBuddy.Api/

RUN dotnet restore backend/PocketBuddy.Api/PocketBuddy.Api.csproj

# Copy backend source and publish
COPY backend/ backend/
RUN dotnet publish backend/PocketBuddy.Api/PocketBuddy.Api.csproj \
    -c Release \
    -o /app/publish \
    --no-restore

FROM mcr.microsoft.com/dotnet/aspnet:10.0 AS runtime
WORKDIR /app

COPY --from=build /app/publish .

USER app
EXPOSE 8080

# Render injects PORT at runtime; fall back to 8080 locally
ENTRYPOINT ["sh", "-c", "ASPNETCORE_URLS=http://0.0.0.0:${PORT:-8080} exec dotnet PocketBuddy.Api.dll"]
