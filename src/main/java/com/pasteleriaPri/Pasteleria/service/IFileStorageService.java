package com.pasteleriaPri.Pasteleria.service;

import org.springframework.web.multipart.MultipartFile;

/**
 * Writes uploaded files outside the JAR so they survive a rebuild/redeploy, and
 * hands back the URL path they are served from (wired up by UploadWebConfig).
 */
public interface IFileStorageService {

    /** Stores the file and returns the URL it is now reachable at, e.g. "/uploads/&lt;name&gt;". */
    String store(MultipartFile file);
}
