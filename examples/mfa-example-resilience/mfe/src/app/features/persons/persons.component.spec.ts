import { TestBed } from '@angular/core/testing';
import { HttpErrorResponse } from '@angular/common/http';
import { PersonsComponent } from './persons.component';
import { PersonsService } from './persons.service';

describe('PersonsComponent: find persons', () => {
  async function searchFailingWith(failure: HttpErrorResponse, lastName: string): Promise<HTMLElement> {
    const findByLastName = vi.fn().mockRejectedValue(failure);
    await TestBed.configureTestingModule({
      imports: [PersonsComponent],
      providers: [{ provide: PersonsService, useValue: { findByLastName } }]
    }).compileComponents();
    const fixture = TestBed.createComponent(PersonsComponent);
    const component = fixture.componentInstance as unknown as { searchLastName: string; findPersons(): void };
    component.searchLastName = lastName;
    component.findPersons();
    await fixture.whenStable();
    fixture.detectChanges();
    return fixture.nativeElement as HTMLElement;
  }

  it('tells that nobody was found when the service answers 404', async () => {
    const page = await searchFailingWith(new HttpErrorResponse({ status: 404, statusText: 'Not Found' }), 'Ghost');

    expect(page.querySelector('.error-banner')).toBeNull();
    expect(page.querySelector('p.loading')?.textContent?.trim()).toBe('No persons found for “Ghost”.');
  });

  it('shows an error when the search fails otherwise', async () => {
    const page = await searchFailingWith(
      new HttpErrorResponse({ status: 500, statusText: 'Internal Server Error', error: { title: 'Internal Server Error', status: 500, detail: 'Something broke' } }),
      'Smith'
    );

    expect(page.querySelector('.error-banner')?.textContent?.trim()).toBe('Something broke');
    expect(page.querySelector('p.loading')).toBeNull();
  });
});
