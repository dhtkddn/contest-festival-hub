package kr.yeollimpyo.region.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.Duration;
import java.util.List;
import kr.yeollimpyo.region.application.RegionDirectory;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "지역")
@RestController
@RequestMapping("/api/v1")
public class RegionController {

    private final RegionDirectory regions;

    public RegionController(RegionDirectory regions) {
        this.regions = regions;
    }

    @Operation(summary = "시도와 시군구", description = "행정표준코드 기준. 시군구는 시·군·자치구 단위(일반구는 시에 묶음).")
    @GetMapping("/regions")
    public ResponseEntity<List<RegionDirectory.Sido>> regions() {
        return ResponseEntity.ok().cacheControl(CacheControl.maxAge(Duration.ofHours(1)).cachePublic())
                .body(regions.tree());
    }
}
