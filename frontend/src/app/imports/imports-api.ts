import { HttpClient, HttpEventType } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { concat, filter, map, Observable, of, switchMap } from 'rxjs';
import { CreateImportResponse } from './import.models';

export const IMPORTS_URL = '/api/imports';

@Injectable({ providedIn: 'root' })
export class ImportsApi {
  private readonly http = inject(HttpClient);

  /**
   * Registers an import job, then PUTs the file straight to S3 with the pre-signed URL.
   * Emits upload progress from 0 to 1; completes once S3 has accepted the object.
   */
  uploadCsv(file: File): Observable<number> {
    return this.http
      .post<CreateImportResponse>(IMPORTS_URL, { filename: file.name })
      .pipe(switchMap((target) => concat(of(0), this.putToS3(target, file))));
  }

  private putToS3(target: CreateImportResponse, file: File): Observable<number> {
    return this.http
      .request(target.method, target.uploadUrl, {
        body: file,
        headers: target.uploadHeaders,
        reportProgress: true,
        observe: 'events',
        responseType: 'text',
      })
      .pipe(
        filter((event) => event.type === HttpEventType.UploadProgress || event.type === HttpEventType.Response),
        map((event) =>
          event.type === HttpEventType.UploadProgress ? (event.total ? event.loaded / event.total : 0) : 1,
        ),
      );
  }
}
