import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { App } from './app';

describe('App', () => {
  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [App],
      providers: [provideRouter([])]
    }).compileComponents();
  });

  afterEach(() => {
    vi.restoreAllMocks();
    vi.unstubAllGlobals();
  });

  it('should create the app', () => {
    const fixture = TestBed.createComponent(App);
    const app = fixture.componentInstance;
    expect(app).toBeTruthy();
  });

  it('should render title', async () => {
    const fixture = TestBed.createComponent(App);
    await fixture.whenStable();
    const compiled = fixture.nativeElement as HTMLElement;
    expect(compiled.querySelector('h1')?.textContent).toContain('Familiebanden MFE');
  });

  it('logs out with a form that carries the masked CSRF token, so that the browser follows the MFA to the identity provider', async () => {
    const fetch = vi.fn().mockResolvedValue(new Response(JSON.stringify(
      { headerName: 'X-XSRF-TOKEN', parameterName: '_csrf', token: '<a-masked-token>' })));
    vi.stubGlobal('fetch', fetch);
    const submitted: HTMLFormElement[] = [];
    vi.spyOn(HTMLFormElement.prototype, 'submit').mockImplementation(function (this: HTMLFormElement) {
      submitted.push(this);
    });
    const fixture = TestBed.createComponent(App);
    await fixture.whenStable();
    const page = fixture.nativeElement as HTMLElement;

    const logout = [...page.querySelectorAll('button')].find(button => button.textContent?.trim() === 'Afmelden');
    logout?.click();
    await vi.waitFor(() => expect(submitted).toHaveLength(1));

    expect(fetch).toHaveBeenCalledWith('/auth/csrf', expect.objectContaining({ cache: 'no-store' }));
    const form = submitted[0];
    expect(form.method).toBe('post');
    expect(form.getAttribute('action')).toBe('/auth/logout');
    expect([...new FormData(form).entries()]).toEqual([['_csrf', '<a-masked-token>']]);
  });
});
