package com.pasteleriaPri.Pasteleria.service;

import com.pasteleriaPri.Pasteleria.exception.InvalidProductDataException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

@Service
public class FileStorageService implements IFileStorageService {

    // Resolved relative to the JVM's working directory, not the classpath - this
    // is what makes the folder survive a repackage. UploadWebConfig reads the
    // same property so the two never point at different places.
    @Value("${app.uploads.dir:./uploads}")
    private String uploadsDir;

    @Override
    public String store(MultipartFile file) {
        try {
            Path targetDir = Path.of(uploadsDir);
            Files.createDirectories(targetDir);

            // UUID prefix: two admins uploading "cake.jpg" on different products
            // must not overwrite each other.
            String extension = extensionOf(file.getOriginalFilename());
            String filename = UUID.randomUUID() + extension;

            Files.copy(file.getInputStream(), targetDir.resolve(filename));
            return "/uploads/" + filename;
        } catch (IOException e) {
            throw new InvalidProductDataException("No se pudo guardar la imagen.");
        }
    }

    private String extensionOf(String originalFilename) {
        if (originalFilename == null) {
            return "";
        }
        int dot = originalFilename.lastIndexOf('.');
        return dot >= 0 ? originalFilename.substring(dot).toLowerCase() : "";
    }
}
