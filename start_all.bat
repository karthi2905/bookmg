@echo off
title BookMg Platform Launcher
echo ===================================================================
echo               Launching BookMg Microservices Platform              
echo ===================================================================
echo.
echo [1/5] Starting Auth Service (Port 8081)...
start "BookMg - Auth Service [8081]" cmd /k "mvn spring-boot:run -pl auth-service"
timeout /t 5 /nobreak >nul

echo [2/5] Starting Resource Service (Port 8082)...
start "BookMg - Resource Service [8082]" cmd /k "mvn spring-boot:run -pl resource-service"
timeout /t 5 /nobreak >nul

echo [3/5] Starting Booking Service (Port 8083)...
start "BookMg - Booking Service [8083]" cmd /k "mvn spring-boot:run -pl booking-service"
timeout /t 5 /nobreak >nul

echo [4/5] Starting API Gateway (Port 8080)...
start "BookMg - API Gateway [8080]" cmd /k "mvn spring-boot:run -pl api-gateway"
timeout /t 5 /nobreak >nul

echo [5/5] Starting React 18 + Vite Frontend (Port 5173)...
start "BookMg - Frontend [5173]" cmd /k "cd frontend && npm run dev"

echo.
echo ===================================================================
echo  All 5 services launched!
echo  - Frontend Web App:  http://localhost:5173
echo  - API Gateway:       http://localhost:8080
echo  - Auth Service:      http://localhost:8081
echo  - Resource Service:  http://localhost:8082
echo  - Booking Service:   http://localhost:8083
echo ===================================================================
pause
