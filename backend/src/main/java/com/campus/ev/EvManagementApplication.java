package com.campus.ev;

import com.campus.ev.entity.ParkingLot;
import com.campus.ev.entity.Vehicle;
import com.campus.ev.repository.ParkingLotRepository;
import com.campus.ev.repository.VehicleRepository;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.time.LocalDateTime;

@SpringBootApplication
public class EvManagementApplication {
    public static void main(String[] args) {
        SpringApplication.run(EvManagementApplication.class, args);
    }

    @Bean
    public WebMvcConfigurer corsConfigurer() {
        return new WebMvcConfigurer() {
            @Override
            public void addCorsMappings(CorsRegistry registry) {
                registry.addMapping("/**")
                        .allowedOrigins("http://localhost:5173", "http://localhost:3000", "http://127.0.0.1:5173")
                        .allowedMethods("GET", "POST", "PUT", "DELETE", "OPTIONS")
                        .allowedHeaders("*")
                        .allowCredentials(true);
            }
        };
    }

    @Bean
    public CommandLineRunner initData(VehicleRepository vehicleRepository, ParkingLotRepository parkingLotRepository) {
        return args -> {
            // 初始化停车点数据
            if (parkingLotRepository.count() == 0) {
                ParkingLot p1 = ParkingLot.builder()
                        .name("教学区停车点")
                        .location("教学楼A栋门口")
                        .totalSpaces(30)
                        .occupiedSpaces(10)
                        .latitude(30.2156)
                        .longitude(103.8714)
                        .description("教学区主要停车点")
                        .build();

                ParkingLot p2 = ParkingLot.builder()
                        .name("宿舍区停车点")
                        .location("学生宿舍1栋楼下")
                        .totalSpaces(50)
                        .occupiedSpaces(25)
                        .latitude(30.2134)
                        .longitude(103.8742)
                        .description("宿舍区主要停车点")
                        .build();

                ParkingLot p3 = ParkingLot.builder()
                        .name("实验楼停车点")
                        .location("实验楼旁")
                        .totalSpaces(20)
                        .occupiedSpaces(5)
                        .latitude(30.2178)
                        .longitude(103.8695)
                        .description("实验楼区域停车点")
                        .build();

                parkingLotRepository.save(p1);
                parkingLotRepository.save(p2);
                parkingLotRepository.save(p3);
            }

            // 初始化车辆数据
            if (vehicleRepository.count() == 0) {
                // 获取第一个停车点
                ParkingLot firstParkingLot = parkingLotRepository.findAll().get(0);

                Vehicle v1 = Vehicle.builder()
                        .vehicleNumber("EV001")
                        .parkingLotId(firstParkingLot.getId())
                        .status(Vehicle.VehicleStatus.IN_USE)
                        .batteryLevel(100)
                        .totalMileage(0)
                        .deploymentTime(LocalDateTime.now())
                        .build();

                Vehicle v2 = Vehicle.builder()
                        .vehicleNumber("EV002")
                        .parkingLotId(firstParkingLot.getId())
                        .status(Vehicle.VehicleStatus.IN_USE)
                        .batteryLevel(85)
                        .totalMileage(0)
                        .deploymentTime(LocalDateTime.now())
                        .build();

                vehicleRepository.save(v1);
                vehicleRepository.save(v2);
            }
        };
    }
}