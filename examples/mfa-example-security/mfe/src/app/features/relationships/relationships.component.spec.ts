import { TestBed } from '@angular/core/testing';
import { HttpErrorResponse } from '@angular/common/http';
import { RelationshipsComponent } from './relationships.component';
import { RelationshipsService } from './relationships.service';
import { appConfig } from '../../app.config';

describe('RelationshipsComponent: find relations', () => {
  async function searchFailingWith(failure: HttpErrorResponse, soort: string, achternaam: string): Promise<HTMLElement> {
    const findRelations = vi.fn().mockRejectedValue(failure);
    await TestBed.configureTestingModule({
      imports: [RelationshipsComponent],
      providers: [{ provide: RelationshipsService, useValue: { findRelations } }]
    }).compileComponents();
    const fixture = TestBed.createComponent(RelationshipsComponent);
    // ngOnInit searches once on its own, to show the MFA's 403; let it finish before the search under test.
    fixture.detectChanges();
    await fixture.whenStable();
    const component = fixture.componentInstance as unknown as {
      findForm: { soort: string; achternaam: string };
      findRelations(): void;
    };
    component.findForm = { soort, achternaam };
    component.findRelations();
    await fixture.whenStable();
    fixture.detectChanges();
    return fixture.nativeElement as HTMLElement;
  }

  it('tells that no relations were found when the service answers 404', async () => {
    const page = await searchFailingWith(new HttpErrorResponse({ status: 404, statusText: 'Not Found' }), 'parent', 'Spook');

    expect(page.querySelector('.error-banner')).toBeNull();
    expect(page.querySelector('p.loading')?.textContent?.replace(/\s+/g, ' ').trim()).toBe(
      'Geen “parent” relaties gevonden voor achternaam “Spook”.'
    );
  });

  it('shows an error when the search fails otherwise', async () => {
    const page = await searchFailingWith(
      new HttpErrorResponse({ status: 500, statusText: 'Internal Server Error', error: { title: 'Internal Server Error', status: 500, detail: 'Something broke' } }),
      'parent',
      'Smit'
    );

    expect(page.querySelector('.error-banner')?.textContent?.trim()).toBe('Something broke');
    expect(page.querySelector('p.loading')).toBeNull();
  });
});

describe('RelationshipsComponent: add a relationship', () => {
  it('confirms the relationship with the names that were entered and the type that the MFA returns', async () => {
    const addRelationship = vi.fn().mockResolvedValue({
      id: '44444444-4444-4444-4444-444444444444',
      vanPersoonId: '11111111-1111-1111-1111-111111111111',
      naarPersoonId: '22222222-2222-2222-2222-222222222222',
      soort: 'parent'
    });
    const findRelations = vi.fn().mockResolvedValue([]);
    await TestBed.configureTestingModule({
      imports: [RelationshipsComponent],
      providers: [{ provide: RelationshipsService, useValue: { addRelationship, findRelations } }]
    }).compileComponents();
    const fixture = TestBed.createComponent(RelationshipsComponent);
    const component = fixture.componentInstance as unknown as {
      addForm: { vanVoornaam: string; vanAchternaam: string; naarVoornaam: string; naarAchternaam: string; soort: string };
      addRelationship(): void;
    };
    component.addForm = { vanVoornaam: ' Jan ', vanAchternaam: 'Smit', naarVoornaam: 'Piet', naarAchternaam: ' Smit', soort: 'Parent' };

    component.addRelationship();
    await fixture.whenStable();
    fixture.detectChanges();

    const page = fixture.nativeElement as HTMLElement;
    expect(page.querySelector('.error-banner')).toBeNull();
    expect(page.querySelector('.success-banner')?.textContent?.replace(/\s+/g, ' ').trim()).toBe(
      'Relatie toegevoegd: Jan Smit → parent → Piet Smit'
    );
  });
});

describe('RelationshipsComponent with the real service', () => {
  afterEach(() => vi.restoreAllMocks());

  function problem(status: number, title: string, detail: string): Response {
    return new Response(JSON.stringify({ type: 'about:blank', title, status, detail }), {
      status,
      headers: { 'Content-Type': 'application/problem+json' }
    });
  }

  type Page = {
    element: HTMLElement;
    search(soort: string, achternaam: string): Promise<void>;
    add(): Promise<void>;
  };

  // fetch() answers the app's runtime configuration with {}, and every other request with the given answer
  async function pageWhereFetchAnswers(answer: () => Response): Promise<Page> {
    vi.spyOn(globalThis, 'fetch').mockImplementation(input =>
      Promise.resolve(input === '/config.json' ? new Response('{}', { status: 200 }) : answer())
    );
    await TestBed.configureTestingModule({
      imports: [RelationshipsComponent],
      providers: appConfig.providers
    }).compileComponents();
    const fixture = TestBed.createComponent(RelationshipsComponent);
    // ngOnInit searches once on its own, to show the gateway's 403; let it finish before the request under test.
    fixture.detectChanges();
    await fixture.whenStable();
    const component = fixture.componentInstance as unknown as {
      findForm: { soort: string; achternaam: string };
      addForm: { vanVoornaam: string; vanAchternaam: string; naarVoornaam: string; naarAchternaam: string; soort: string };
      findRelations(): void;
      addRelationship(): void;
    };
    const settle = async () => {
      await fixture.whenStable();
      fixture.detectChanges();
    };
    return {
      element: fixture.nativeElement as HTMLElement,
      search: async (soort, achternaam) => {
        component.findForm = { soort, achternaam };
        component.findRelations();
        await settle();
      },
      add: async () => {
        component.addForm = { vanVoornaam: 'Jan', vanAchternaam: 'Smit', naarVoornaam: 'Piet', naarAchternaam: 'Smit', soort: 'parent' };
        component.addRelationship();
        await settle();
      }
    };
  }

  it("shows the gateway's reason when it refuses a search", async () => {
    const page = await pageWhereFetchAnswers(() => problem(403, 'Forbidden', 'A valid API key is required'));

    await page.search('parent', 'Smit');

    expect(page.element.querySelector('.error-banner')?.textContent?.trim()).toBe('A valid API key is required');
  });

  it('tells that no relations were found when the search is answered 404', async () => {
    const page = await pageWhereFetchAnswers(() => problem(404, 'Not Found', 'No relations found'));

    await page.search('parent', 'Spook');

    expect(page.element.querySelector('.error-banner')).toBeNull();
    expect(page.element.querySelector('p.loading')?.textContent?.replace(/\s+/g, ' ').trim()).toBe(
      'Geen “parent” relaties gevonden voor achternaam “Spook”.'
    );
  });

  it('shows the status, as HttpClient does, when a refused search has no problem details', async () => {
    const page = await pageWhereFetchAnswers(() => new Response('<html>Bad Gateway</html>', { status: 502 }));

    await page.search('parent', 'Smit');

    expect(page.element.querySelector('.error-banner')?.textContent?.trim()).toMatch(/^Http failure response for .*: 502/);
  });

  it("shows the gateway's reason when it refuses a new relationship", async () => {
    const page = await pageWhereFetchAnswers(() => problem(403, 'Forbidden', 'A valid API key is required'));

    await page.add();

    expect(page.element.querySelectorAll('.error-banner')[0]?.textContent?.trim()).toBe('A valid API key is required');
  });
});
