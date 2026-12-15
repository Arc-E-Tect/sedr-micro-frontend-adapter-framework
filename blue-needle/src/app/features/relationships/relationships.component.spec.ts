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
      new HttpErrorResponse({ status: 500, statusText: 'Internal Server Error', error: { title: 'Internal Server Error', status: 500, detail: 'Something broke' } }),
      'parent',
      'Smith'
    );

    expect(page.querySelector('.error-banner')?.textContent?.trim()).toBe('Something broke');
    expect(page.querySelector('p.loading')).toBeNull();
  });
});

describe('RelationshipsComponent: add a relationship', () => {
  it('confirms the relationship with the names that were entered and the type that Family Ties returns', async () => {
    const addRelationship = vi.fn().mockResolvedValue({
      id: '44444444-4444-4444-4444-444444444444',
      fromPersonId: '11111111-1111-1111-1111-111111111111',
      toPersonId: '22222222-2222-2222-2222-222222222222',
      type: 'parent'
    });
    await TestBed.configureTestingModule({
      imports: [RelationshipsComponent],
      providers: [{ provide: RelationshipsService, useValue: { addRelationship } }]
    }).compileComponents();
    const fixture = TestBed.createComponent(RelationshipsComponent);
    const component = fixture.componentInstance as unknown as {
      addForm: { fromFirstName: string; fromLastName: string; toFirstName: string; toLastName: string; type: string };
      addRelationship(): void;
    };
    component.addForm = { fromFirstName: ' John ', fromLastName: 'Smith', toFirstName: 'Jane', toLastName: ' Smith', type: 'Parent' };

    component.addRelationship();
    await fixture.whenStable();
    fixture.detectChanges();

    const page = fixture.nativeElement as HTMLElement;
    expect(page.querySelector('.error-banner')).toBeNull();
    expect(page.querySelector('.success-banner')?.textContent?.replace(/\s+/g, ' ').trim()).toBe(
      'Relationship added: John Smith → parent → Jane Smith'
    );
  });
});
