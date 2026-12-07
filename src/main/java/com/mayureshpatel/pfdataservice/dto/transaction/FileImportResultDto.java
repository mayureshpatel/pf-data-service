package com.mayureshpatel.pfdataservice.dto.transaction;

public record FileImportResultDto(String fileName,
                                  FileImportStatus status,
                                  int savedCount,
                                  String error) {
}
