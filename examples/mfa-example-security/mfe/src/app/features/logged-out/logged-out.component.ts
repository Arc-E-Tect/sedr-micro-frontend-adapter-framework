import { Component } from '@angular/core';

/**
 * The page after the logout, where the identity provider sends the browser
 * (mfe-adapter.login.provider-logout.post-logout-redirect-uri).
 * The link leaves the MFE: the login goes through the MFA to the identity provider.
 */
@Component({
  selector: 'app-logged-out',
  standalone: true,
  template: `
    <section class="panel">
      <p>Je bent afgemeld.</p>
      <a href="/auth/login">Opnieuw aanmelden</a>
    </section>
  `
})
export class LoggedOutComponent {}
