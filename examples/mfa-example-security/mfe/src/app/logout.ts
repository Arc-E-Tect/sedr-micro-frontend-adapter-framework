/** The masked CSRF token for a form, as the MFA's GET /auth/csrf gives it. */
interface FormToken {
  parameterName: string;
  token: string;
}

/**
 * Logs the user out with a form, not with HttpClient: the MFA answers with a redirect to the
 * identity provider's logout (OpenID Connect RP-Initiated Logout 1.0), which only a navigation of
 * the browser follows with the provider's cookies. The provider then sends the browser to /logged-out.
 *
 * <p>A form takes the masked CSRF token, which is new for every request; the cookie's own value is refused.
 */
export async function logOut(): Promise<void> {
  const csrf = await (await fetch('/auth/csrf', { cache: 'no-store' })).json() as FormToken;
  const form = Object.assign(document.createElement('form'), { method: 'POST', action: '/auth/logout' });
  form.append(Object.assign(document.createElement('input'), { type: 'hidden', name: csrf.parameterName, value: csrf.token }));
  document.body.append(form);
  form.submit();
}
