import { TestBed } from '@angular/core/testing';
import { RelationshipsComponent } from './relationships.component';
import { RelationshipsService } from './relationships.service';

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
