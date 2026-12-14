import { TestBed } from '@angular/core/testing';
import { HttpErrorResponse } from '@angular/common/http';
import { RelationshipsComponent } from './relationships.component';
import { RelationshipsService } from './relationships.service';

describe('RelationshipsComponent: find relations', () => {
  async function searchFailingWith(failure: HttpErrorResponse, type: string, lastName: string): Promise<HTMLElement> {
    const findRelations = vi.fn().mockRejectedValue(failure);
    await TestBed.configureTestingModule({
      imports: [RelationshipsComponent],
      providers: [{ provide: RelationshipsService, useValue: { findRelations } }]
    }).compileComponents();
    const fixture = TestBed.createComponent(RelationshipsComponent);
    const component = fixture.componentInstance as unknown as {
      findForm: { type: string; lastName: string };
      findRelations(): void;
    };
    component.findForm = { type, lastName };
    component.findRelations();
    await fixture.whenStable();
    fixture.detectChanges();
    return fixture.nativeElement as HTMLElement;
  }

  it('tells that no relations were found when the service answers 404', async () => {
    const page = await searchFailingWith(new HttpErrorResponse({ status: 404, statusText: 'Not Found' }), 'parent', 'Ghost');

    expect(page.querySelector('.error-banner')).toBeNull();
    expect(page.querySelector('p.loading')?.textContent?.replace(/\s+/g, ' ').trim()).toBe(
      'No “parent” relations found for last name “Ghost”.'
    );
  });

  it('shows an error when the search fails otherwise', async () => {
    const page = await searchFailingWith(
      new HttpErrorResponse({ status: 500, statusText: 'Internal Server Error', error: { message: 'Something broke' } }),
      'parent',
      'Smith'
    );

    expect(page.querySelector('.error-banner')?.textContent?.trim()).toBe('Something broke');
    expect(page.querySelector('p.loading')).toBeNull();
  });
});
