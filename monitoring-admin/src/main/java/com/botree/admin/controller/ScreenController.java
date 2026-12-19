package com.botree.admin.controller;

import com.botree.admin.entity.Screen;
import com.botree.admin.repository.ScreenRepo;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/screens")
@RequiredArgsConstructor
public class ScreenController {

    private final ScreenRepo repo;

    @GetMapping
    public List<Screen> list() { return repo.findAll(); }

    @PostMapping
    @PreAuthorize("@perm.has('ROLE_MANAGE')")
    public Screen save(@RequestBody Screen s) { return repo.save(s); }
}
