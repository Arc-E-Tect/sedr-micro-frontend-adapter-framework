import { HttpInterceptorFn, HttpRequest, HttpHandlerFn, HttpEvent } from '@angular/common/http';
import { Observable, throwError } from 'rxjs';
import { catchError } from 'rxjs/operators';
import { environment } from '../environments/environment';

/**
 * HTTP interceptor that sends the MFE's API key with every outbound request
 * and redirects to the login page on 401 Unauthorized responses.
 *
 * <p>The API gateway checks the key and tells the MFA the result in the headers
 * X-API-Key-Validated and X-API-Key-Scope. Only the gateway may set those.
 *
 * <p>The key is public, because the browser gets it with the JavaScript: it identifies
 * this application, not the user, and is no substitute for the session.
 */
export const apiKeyInterceptor: HttpInterceptorFn = (
  req: HttpRequest<unknown>,
  next: HttpHandlerFn
): Observable<HttpEvent<unknown>> => {
  const modifiedReq = req.clone({
    setHeaders: {
      'X-API-Key': environment.apiKey
    }
  });

  return next(modifiedReq).pipe(
    catchError(error => {
      if (error.status === 401) {
        window.location.href = '/auth/login';
      }
      return throwError(() => error);
    })
  );
};
