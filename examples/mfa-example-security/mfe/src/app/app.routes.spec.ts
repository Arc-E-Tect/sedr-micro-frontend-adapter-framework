import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { RouterTestingHarness } from '@angular/router/testing';
import { routes } from './app.routes';

describe('routes', () => {
  it('show the page after the logout to everybody, without asking the MFA for a session', async () => {
    // No HttpClient: a guard that asked the MFA would fail the navigation
    TestBed.configureTestingModule({ providers: [provideRouter(routes)] });
    const harness = await RouterTestingHarness.create();

    await harness.navigateByUrl('/logged-out');

    const page = harness.routeNativeElement as HTMLElement;
    expect(page.textContent).toContain('Je bent afgemeld.');
    // A link, not a route: the login leaves the MFE for the MFA and the identity provider
    expect(page.querySelector('a[href="/auth/login"]')?.textContent?.trim()).toBe('Opnieuw aanmelden');
  });
});
